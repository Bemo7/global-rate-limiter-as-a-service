#!/usr/bin/env bash
# Inject or clear faults.
# Usage:
#   bench/scripts/fault.sh redis-down        # cut every instance off from Redis
#   bench/scripts/fault.sh redis-up          # restore Redis
#   bench/scripts/fault.sh redis-slow 500    # add 500 ms latency to Redis replies
#   bench/scripts/fault.sh redis-fast        # remove the added latency
#   bench/scripts/fault.sh kafka-down        # stop the Kafka broker
#   bench/scripts/fault.sh kafka-up          # start it again
set -euo pipefail

TOXI=${TOXIPROXY_URL:-http://localhost:8474}
KAFKA_CONTAINER=${KAFKA_CONTAINER:-kafka-rtl-1}

case "${1:-}" in
  redis-down)
    curl -sf -X POST "$TOXI/proxies/redis" -d '{"enabled":false}' >/dev/null ;;
  redis-up)
    curl -sf -X POST "$TOXI/proxies/redis" -d '{"enabled":true}' >/dev/null ;;
  redis-slow)
    MS=${2:?usage: fault.sh redis-slow <milliseconds>}
    curl -sf -X POST "$TOXI/proxies/redis/toxics" \
      -d "{\"name\":\"latency\",\"type\":\"latency\",\"stream\":\"downstream\",\"attributes\":{\"latency\":$MS}}" >/dev/null ;;
  redis-fast)
    curl -sf -X DELETE "$TOXI/proxies/redis/toxics/latency" >/dev/null || true ;;
  kafka-down)
    docker stop "$KAFKA_CONTAINER" >/dev/null ;;
  kafka-up)
    docker start "$KAFKA_CONTAINER" >/dev/null ;;
  *)
    echo "usage: fault.sh redis-down|redis-up|redis-slow <ms>|redis-fast|kafka-down|kafka-up" >&2
    exit 1 ;;
esac
echo "fault: $*"
