#!/usr/bin/env bash
# Run the full benchmark matrix, then analyse it. Takes roughly 4-5 hours.
# Usage (from the repo root): bench/scripts/run_all.sh
# Tip: close other apps first, plug in the laptop, and record your machine specs.
set -euo pipefail
cd "$(cd "$(dirname "$0")/../.." && pwd)"
RUN=bench/scripts/run.sh

for n in 1 2 4; do
  for r in 1 2 3 4 5; do $RUN E1 "$n" "$r"; done
done
for n in 1 2 4; do
  for r in 1 2 3 4 5; do $RUN E3 "$n" "$r"; done
done
for r in 1 2 3 4 5; do $RUN E4 2 "$r"; done
for n in 1 2 4; do
  for r in 1 2 3; do $RUN E2 "$n" "$r"; done
done
for r in 1 2 3; do $RUN E5 2 "$r"; done

# Mitigation: the same Redis outage with a 250 ms Redis client timeout.
for n in 1 2 4; do
  for r in 1 2 3; do REDIS_TIMEOUT=250ms TAG=timeout250 $RUN E3 "$n" "$r"; done
done

python3 bench/analysis/analyze.py bench/results
