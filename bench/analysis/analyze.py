"""Analyse the rate-limiter benchmark runs.

Reads every <id>.k6.json / <id>.meta.json pair written by bench/scripts/run.sh and writes:
  summary.csv          one row per run and period (pre-fault / during / after, or "all")
  aggregate.csv        median, min and max across repeated runs
  e2_stages.csv        throughput and latency per load level (E2)
  figures/*.png        a timeline per run, plus the headline comparison charts

Usage (from the repo root):
  pip install -r bench/analysis/requirements.txt
  python3 bench/analysis/analyze.py bench/results
"""
import json
import sys
from pathlib import Path

import matplotlib
import numpy as np
import pandas as pd

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402

# Keep in sync with LEVELS in bench/k6/ramp-throughput.js (10 s ramp + 50 s hold each).
E2_LEVELS = [100, 250, 500, 1000, 1500, 2000]
E2_STAGE_SECONDS, E2_RAMP_SECONDS = 60, 10


# --- Loading -------------------------------------------------------------------------
def load_requests(path: Path) -> pd.DataFrame:
    """One row per /rate-limit/check request: time, latency, status, scenario."""
    rows = []
    with path.open() as fh:
        for line in fh:
            if '"http_req_duration"' not in line:
                continue
            rec = json.loads(line)
            if rec.get("type") != "Point" or rec.get("metric") != "http_req_duration":
                continue
            tags = rec["data"].get("tags", {})
            if tags.get("name") != "check":
                continue
            rows.append((rec["data"]["time"], rec["data"]["value"],
                         tags.get("status", "0"), tags.get("scenario", "")))
    df = pd.DataFrame(rows, columns=["time", "latency_ms", "status", "scenario"])
    if df.empty:
        return df
    # k6 timestamps each sample when the response completes.
    df["time"] = pd.to_datetime(df["time"], utc=True, format="ISO8601")
    df["status"] = pd.to_numeric(df["status"], errors="coerce").fillna(0).astype(int)
    df = df.sort_values("time").reset_index(drop=True)
    df["t"] = (df["time"] - df["time"].iloc[0]).dt.total_seconds()
    return df


# --- Metrics -------------------------------------------------------------------------
def max_in_any_window(times: np.ndarray, width: float) -> int:
    """Largest number of events inside any interval [t, t + width)."""
    if len(times) == 0:
        return 0
    times = np.sort(times)
    ends = np.searchsorted(times, times + width, side="left")
    return int((ends - np.arange(len(times))).max())


def period_metrics(df: pd.DataFrame, quota: int, window: float, start: float, end: float) -> dict:
    sub = df[(df["t"] >= start) & (df["t"] < end)]
    seconds = max(end - start, 1e-9)
    admitted = sub[sub["status"] == 200]
    out = {
        "seconds": round(seconds, 1),
        "requests": len(sub),
        "achieved_rps": len(sub) / seconds,
        "admitted": len(admitted),
        "rejected": int((sub["status"] == 429).sum()),
        "errors": int((~sub["status"].isin([200, 429])).sum()),
        "p50_ms": sub["latency_ms"].quantile(0.50),
        "p95_ms": sub["latency_ms"].quantile(0.95),
        "p99_ms": sub["latency_ms"].quantile(0.99),
        "max_ms": sub["latency_ms"].max(),
    }
    out["error_rate"] = out["errors"] / len(sub) if len(sub) else np.nan

    # Admitted per window: full window-length bins from the start of the period.
    full_bins = int(seconds // window)
    if full_bins > 0:
        bins = ((admitted["t"] - start) // window).astype(int)
        counts = bins[bins < full_bins].value_counts().reindex(range(full_bins), fill_value=0)
        out["admitted_per_window_mean"] = counts.mean()
        out["admitted_per_window_max"] = counts.max()
        # Ideal = quota per window. 0 = exact, +1.0 = twice the quota, -0.5 = half.
        out["over_admission_mean"] = counts.mean() / quota - 1
    worst = max_in_any_window(admitted["t"].to_numpy(), window)
    out["worst_window_admitted"] = worst
    out["over_admission_worst"] = worst / quota - 1
    return out


def recovery_seconds(df, quota, window, fault_end):
    """Seconds after the fault ends until a full window admits ~quota (±10%) with no errors."""
    t = fault_end
    while t + window <= df["t"].max():
        sub = df[(df["t"] >= t) & (df["t"] < t + window)]
        admitted = (sub["status"] == 200).sum()
        errors = (~sub["status"].isin([200, 429])).sum()
        if errors == 0 and abs(admitted - quota) <= 0.1 * quota:
            return t - fault_end
        t += 1.0
    return np.nan


# --- Per-run analysis -------------------------------------------------------------------
def analyse_run(df: pd.DataFrame, meta: dict) -> list[dict]:
    quota, window, warmup = meta["quota"], float(meta["window"]), float(meta.get("warmup", 0))
    base = {k: meta.get(k) for k in ("id", "exp", "n", "run", "tag", "quota", "window", "redis_timeout")}
    end = df["t"].max()
    rows = []

    if meta.get("fault_start"):
        t0 = df["time"].iloc[0].timestamp()
        fs, fe = meta["fault_start"] - t0, meta["fault_end"] - t0
        for name, a, b in (("before", warmup, fs), ("during", fs, fe), ("after", fe, end)):
            rows.append({**base, "period": name, **period_metrics(df, quota, window, a, b)})
        rows[-1]["recovery_s"] = recovery_seconds(df, quota, window, fe)
    elif meta["exp"] == "E4":
        row = {**base, "period": "all", **period_metrics(df, quota, window, 0, end + 1e-6)}
        for scen in ("before", "after"):
            row[f"admitted_{scen}_boundary"] = int(((df["scenario"] == scen) & (df["status"] == 200)).sum())
        rows.append(row)
    else:
        rows.append({**base, "period": "all", **period_metrics(df, quota, window, warmup, end + 1e-6)})
    return rows


def e2_stages(df: pd.DataFrame, meta: dict) -> list[dict]:
    rows = []
    for i, level in enumerate(E2_LEVELS):
        a = i * E2_STAGE_SECONDS + E2_RAMP_SECONDS
        b = (i + 1) * E2_STAGE_SECONDS
        m = period_metrics(df, meta["quota"], meta["window"], a, b)
        rows.append({"id": meta["id"], "n": meta["n"], "run": meta["run"], "tag": meta.get("tag", ""),
                     "offered_rps": level, **{k: m[k] for k in
                     ("achieved_rps", "p50_ms", "p99_ms", "error_rate")}})
    return rows


def plot_timeline(df: pd.DataFrame, meta: dict, path: Path) -> None:
    quota, window = meta["quota"], float(meta["window"])
    fig, (top, bottom) = plt.subplots(2, 1, figsize=(10, 6), sharex=True)
    admitted = df[df["status"] == 200]
    all_bins = np.arange(0, (df["t"].max() // window) * window, window)  # full windows only
    bins = (admitted["t"] // window) * window
    counts = bins.value_counts().reindex(all_bins, fill_value=0)  # keep empty windows as 0
    top.step(counts.index, counts.values, where="post", label="admitted per window")
    top.axhline(quota, color="black", linestyle="--", linewidth=1, label=f"quota ({quota})")
    top.set_ylabel(f"admitted per {window:g} s")
    top.legend(loc="lower left")

    by5 = df.groupby((df["t"] // 5) * 5)
    bottom.plot(by5["latency_ms"].quantile(0.99), label="p99 latency")
    bottom.set_yscale("log")
    bottom.set_ylabel("p99 latency (ms, log)")
    errs = by5["status"].apply(lambda s: (~s.isin([200, 429])).sum())
    if errs.sum():
        ax2 = bottom.twinx()
        ax2.bar(errs.index, errs.values, width=4, alpha=0.3, color="red", label="errors per 5 s")
        ax2.set_ylabel("errors per 5 s")
    bottom.set_xlabel("seconds since first request")

    if meta.get("fault_start"):
        t0 = df["time"].iloc[0].timestamp()
        for ax in (top, bottom):
            ax.axvspan(meta["fault_start"] - t0, meta["fault_end"] - t0, color="grey", alpha=0.2)
        top.text(meta["fault_start"] - t0 + 2, top.get_ylim()[1] * 0.9, "fault", fontsize=9)
    fig.suptitle(meta["id"])
    fig.tight_layout()
    fig.savefig(path, dpi=150)
    plt.close(fig)


# --- Main ----------------------------------------------------------------------------
def main() -> None:
    results = Path(sys.argv[1] if len(sys.argv) > 1 else "bench/results")
    figures = results / "figures"
    figures.mkdir(parents=True, exist_ok=True)

    summary, stages = [], []
    for k6_file in sorted(results.glob("*.k6.json")):
        meta_file = k6_file.with_name(k6_file.name.replace(".k6.json", ".meta.json"))
        if not meta_file.exists():
            print(f"skip {k6_file.name}: no meta file")
            continue
        meta = json.loads(meta_file.read_text())
        df = load_requests(k6_file)
        if df.empty:
            print(f"skip {k6_file.name}: no check requests")
            continue
        print(f"{meta['id']}: {len(df)} requests")
        summary += analyse_run(df, meta)
        if meta["exp"] == "E2":
            stages += e2_stages(df, meta)
        plot_timeline(df, meta, figures / f"{meta['id']}_timeline.png")

    if not summary:
        print("No runs found.")
        return

    s = pd.DataFrame(summary)
    s.to_csv(results / "summary.csv", index=False)

    keys = ["exp", "tag", "n", "period"]
    metrics = ["achieved_rps", "p50_ms", "p99_ms", "error_rate", "over_admission_mean",
               "over_admission_worst", "recovery_s"]
    metrics = [m for m in metrics if m in s.columns]
    agg = s.fillna({"tag": ""}).groupby(keys)[metrics].agg(["median", "min", "max"])
    agg.columns = [f"{m}_{stat}" for m, stat in agg.columns]
    agg = agg.reset_index()
    agg.to_csv(results / "aggregate.csv", index=False)
    print(f"\nWrote {results / 'summary.csv'} and {results / 'aggregate.csv'}")

    # Headline chart: over-admission during the Redis outage vs instance count.
    e3 = agg[(agg["exp"] == "E3") & (agg["period"] == "during")]
    if not e3.empty and "over_admission_mean_median" in e3:
        fig, ax = plt.subplots(figsize=(6, 4))
        for tag, grp in e3.groupby("tag"):
            label = tag or "default Redis timeout"
            y = grp["over_admission_mean_median"]
            err = [y - grp["over_admission_mean_min"], grp["over_admission_mean_max"] - y]
            ax.errorbar(grp["n"], y, yerr=err, marker="o", capsize=4, label=label)
        ax.axhline(0, color="black", linewidth=1)
        ax.set_xlabel("rate-limiter instances (N)")
        ax.set_ylabel("over-admission during outage\n(admitted / quota - 1)")
        ax.set_xticks([1, 2, 4])
        ax.legend()
        fig.tight_layout()
        fig.savefig(figures / "e3_over_admission_vs_n.png", dpi=150)
        plt.close(fig)

    if stages:
        st = pd.DataFrame(stages)
        st.to_csv(results / "e2_stages.csv", index=False)
        med = st.groupby(["n", "offered_rps"])[["achieved_rps", "p99_ms"]].median().reset_index()
        fig, ax = plt.subplots(figsize=(6, 4))
        for n, grp in med.groupby("n"):
            ax.plot(grp["achieved_rps"], grp["p99_ms"], marker="o", label=f"N = {n}")
        ax.set_xlabel("achieved throughput (req/s)")
        ax.set_ylabel("p99 latency (ms)")
        ax.set_yscale("log")
        ax.legend()
        fig.tight_layout()
        fig.savefig(figures / "e2_latency_vs_throughput.png", dpi=150)
        plt.close(fig)
    print(f"Figures in {figures}")


if __name__ == "__main__":
    main()
