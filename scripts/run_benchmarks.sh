#!/usr/bin/env bash
# Reproduces docs/evidence/*: builds the jar, then for N in 1000 and 10000 starts a fresh stack (empty DB),
# seeds N employees, measures latency; runs the detection experiment on the first stack; renders RESULTS.md.
# Requires: docker (with compose), JDK 17+, Maven, python3.
set -euo pipefail
cd "$(dirname "$0")/.."
COMPOSE="docker compose -f docker-compose.yml -f docker-compose.prebuilt.yml"
(cd backend && mvn -B -q -DskipTests package)
export BENCH_ENABLED=true
export SHOW_SQL=false   # SQL logging would distort latency
for N in ${BENCH_SIZES:-1000 10000}; do
  $COMPOSE down -v >/dev/null 2>&1 || true
  $COMPOSE up -d db backend
  for i in $(seq 1 60); do
    [ "$(curl -s -o /dev/null -w '%{http_code}' localhost:8080/api/health/ping)" = 200 ] && break
    sleep 3
  done
  python3 scripts/bench_latency.py --employees "$N"
  if [ "$N" = "$(echo ${BENCH_SIZES:-1000 10000} | awk '{print $1}')" ]; then
    python3 scripts/bench_detection.py
    python3 scripts/bench_round2.py --attribution
  fi
done
$COMPOSE down -v
bash scripts/run_late_events.sh      # fresh stack per size
python3 scripts/render_evidence.py
