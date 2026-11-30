#!/usr/bin/env bash
# Run one benchmark experiment and save the raw results.
# Usage (from the repo root):
#   bench/scripts/run.sh <E1|E2|E3|E4|E5|E6> <instances: 1|2|4> <run number>
#
#   E1  accuracy, steady 50 req/s for 3 min
#   E2  throughput/latency ceiling, 100 -> 2,000 req/s
#   E3  Redis cut off from 1:00 to 3:00 of a 4-min run
#   E4  fixed-window boundary burst
#   E5  Kafka stopped from 1:00 to 3:00 of a 4-min run
#   E6  Redis slowed by SLOW_MS (default 500 ms) from 1:00 to 3:00
#
# Optional environment variables:
#   QUOTA (100)  WINDOW (10)  RATE (50)  REDIS_TIMEOUT (60s)  TAG (label added to the run id)
#
# Output: bench/results/<id>.k6.json (every request) and <id>.meta.json (settings, fault times)
set -euo pipefail

EXP=${1:?experiment: E1..E6}
N=${2:?instances: 1, 2 or 4}
RUN=${3:?run number}
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

QUOTA=${QUOTA:-100}
WINDOW=${WINDOW:-10}
RATE=${RATE:-50}
export REDIS_TIMEOUT=${REDIS_TIMEOUT:-60s}
OUT=bench/results
mkdir -p "$OUT"
ID="${EXP}_n${N}_r${RUN}${TAG:+_$TAG}"

if [ -f "$OUT/$ID.meta.json" ] && [ "${FORCE:-0}" != "1" ]; then
  echo "Skipping $ID (already done)"; exit 0
fi

now() { python3 -c 'import time; print(f"{time.time():.3f}")'; }

WARMUP=30
FAULT_START=null
FAULT_END=null
K6_STATUS=0
case "$EXP" in
  E2) QUOTA=${QUOTA_E2:-1000000000}; WINDOW=60; WARMUP=0 ;;
  E4) WARMUP=0 ;;
esac

bench/scripts/scale.sh "$N"

k6run() {
  k6 run --quiet \
    -e BASE_URL="${BASE_URL:-http://localhost/rate-limiter}" \
    -e QUOTA="$QUOTA" -e WINDOW="$WINDOW" -e RATE="$RATE" \
    --out "json=$OUT/$ID.k6.json" "$@"
}

with_fault() { # $1 = fault on, $2 = fault off
  k6run -e DURATION=4m -e STRICT=0 bench/k6/steady-load.js &
  local pid=$!
  sleep 60;  FAULT_START=$(now); bench/scripts/fault.sh $1
  sleep 120; FAULT_END=$(now);   bench/scripts/fault.sh $2
  wait "$pid" || K6_STATUS=$?
}

echo "=== $ID (quota=$QUOTA, window=${WINDOW}s, redis timeout=$REDIS_TIMEOUT)"
case "$EXP" in
  E1) k6run -e DURATION=3m bench/k6/steady-load.js || K6_STATUS=$? ;;
  E2) k6run bench/k6/ramp-throughput.js || K6_STATUS=$? ;;
  E3) with_fault redis-down redis-up ;;
  E4) k6run bench/k6/window-boundary.js || K6_STATUS=$? ;;
  E5) with_fault kafka-down kafka-up ;;
  E6) with_fault "redis-slow ${SLOW_MS:-500}" redis-fast ;;
  *) echo "Unknown experiment: $EXP" >&2; exit 1 ;;
esac

cat > "$OUT/$ID.meta.json" <<EOF
{
  "id": "$ID", "exp": "$EXP", "n": $N, "run": $RUN, "tag": "${TAG:-}",
  "quota": $QUOTA, "window": $WINDOW, "rate": $RATE, "warmup": $WARMUP,
  "fault_start": $FAULT_START, "fault_end": $FAULT_END,
  "redis_timeout": "$REDIS_TIMEOUT", "k6_exit": $K6_STATUS,
  "git_commit": "$(git rev-parse --short HEAD 2>/dev/null || echo unknown)"
}
EOF
echo "Saved $OUT/$ID.k6.json (k6 exit code $K6_STATUS)"

# Let circuit breakers close and caches expire before the next run.
case "$EXP" in E3|E5|E6) sleep "${COOLDOWN:-75}" ;; esac
