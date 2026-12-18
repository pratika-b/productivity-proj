#!/usr/bin/env bash
# Late/out-of-order event experiment on a FRESHLY seeded stack per size (no other benchmark traffic in the database).
# Writes docs/evidence/late-events-<N>.json. Requires docker, the host-built jar, python3.
set -euo pipefail
cd "$(dirname "$0")/.."
COMPOSE="docker compose -f docker-compose.yml -f docker-compose.prebuilt.yml"
export BENCH_ENABLED=true SHOW_SQL=false
for N in ${BENCH_SIZES:-1000 10000}; do
  $COMPOSE down -v >/dev/null 2>&1 || true
  $COMPOSE up -d db backend
  for i in $(seq 1 60); do
    [ "$(curl -s -o /dev/null -w '%{http_code}' localhost:8080/api/health/ping)" = 200 ] && break
    sleep 3
  done
  python3 scripts/bench_round2.py --seed-employees "$N" --late "$N"
done
$COMPOSE down -v
