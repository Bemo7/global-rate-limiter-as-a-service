#!/usr/bin/env bash
# Start the stack with N rate-limiter instances (1, 2 or 4) behind nginx.
# Usage (from the repo root): bench/scripts/scale.sh <1|2|4>
# Set REBUILD=1 to rebuild images (otherwise existing images are reused).
set -euo pipefail

N=${1:?usage: scale.sh <1|2|4>}
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"
COMPOSE=(docker compose -f docker-compose.yml -f bench/docker-compose.bench.yml)

if [ ! -f "bench/nginx/n$N/default.conf" ]; then
  echo "No nginx config for N=$N. Use 1, 2 or 4." >&2
  exit 1
fi
mkdir -p bench/nginx/active
cp "bench/nginx/n$N/default.conf" bench/nginx/active/default.conf

KEEP=()
for i in $(seq 1 "$N"); do KEEP+=("rate-limiter-service-$i"); done

BUILD_FLAG=()
[ "${REBUILD:-0}" = "1" ] && BUILD_FLAG=(--build)

echo "Starting infrastructure and ${KEEP[*]}..."
"${COMPOSE[@]}" up -d "${BUILD_FLAG[@]}" redis toxiproxy postgres kafka-1 analytics-service "${KEEP[@]}"

# Stop instances that are not part of this configuration.
for i in 1 2 3 4; do
  if [ "$i" -gt "$N" ]; then
    "${COMPOSE[@]}" stop "rate-limiter-service-$i" >/dev/null 2>&1 || true
  fi
done

# Make sure Redis traffic is flowing (a previous E3 run may have left it disabled).
"$ROOT/bench/scripts/fault.sh" redis-up >/dev/null 2>&1 || true

"${COMPOSE[@]}" up -d --force-recreate nginx

# Readiness: creating a client goes through nginx to an instance and Postgres,
# without touching the Redis circuit breaker. Probing /rate-limit/check with an
# unknown client would count as a Redis failure and could open the breaker.
echo "Waiting for $N instance(s) behind nginx..."
ok=0
for _ in $(seq 1 120); do
  code=$(curl -s -o /dev/null -w '%{http_code}' -X POST http://localhost/rate-limiter/clients \
    -H 'Content-Type: application/json' \
    -d '{"name":"readiness-probe","quota":1,"windowSeconds":1}' || true)

  if [ "$code" = "200" ]; then
    echo "Successful probe request $code"
    ok=$((ok + 1));
  else
    echo "Failed probe request => $code"
    ok=0;
  fi
  if [ "$ok" -ge $((N * 3)) ]; then
    echo "Ready."
    exit 0
  fi
  sleep 2
done
echo "The stack did not become ready. Check: docker compose logs" >&2
exit 1