#!/usr/bin/env bash
# Demonstrates DB-level append-only protection on a real PostgreSQL 16 (docker compose) and records the transcript to
# docs/evidence/db-hardening.txt. Requires docker + the host-built jar (cd backend && mvn -DskipTests package).
# Everything printed is the literal output of the commands; nothing is typed by hand.
set -uo pipefail
cd "$(dirname "$0")/.."
OUT=docs/evidence/db-hardening.txt
C="docker compose -f docker-compose.yml -f docker-compose.prebuilt.yml"
CH="$C -f docker-compose.hardened.yml"
APPPW=athena_app_password
API=http://localhost:8080/api
exec > >(tee "$OUT") 2>&1

jq_() { python3 -c "import sys,json; d=json.load(sys.stdin); print(eval(sys.argv[1]))" "$1"; }
login() { TOKEN=$(curl -s -X POST $API/auth/login -H 'Content-Type: application/json' -d '{"email":"admin@athena.dev","password":"Admin@123"}' | jq_ "d['data']['accessToken']"); }
call() { curl -s -X "$1" "$API$2" -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' ${3:+-d "$3"}; }
wait_up() { for i in $(seq 1 60); do [ "$(curl -s -o /dev/null -w '%{http_code}' localhost:8080/api/health/ping)" = 200 ] && return 0; sleep 3; done; echo "backend did not start"; return 1; }
psql_app() { docker exec -e PGPASSWORD=$APPPW athena-db psql -h 127.0.0.1 -U athena_app -d athena_dev -v ON_ERROR_STOP=0 -c "$1" 2>&1; }
psql_owner() { docker exec athena-db psql -U athena -d athena_dev -c "$1" 2>&1; }
step() { echo; echo "=== $* ==="; }

echo "run at (UTC): $(date -u +%FT%TZ); git $(git rev-parse --short HEAD)"; docker --version
$C down -v >/dev/null 2>&1
step "Phase 1: owner role creates the schema (ddl-auto=update)"
$C up -d db backend >/dev/null 2>&1; wait_up || exit 1; login
echo "sync mock feed:"; call POST "/eoffice/sync" | head -c 300; echo
echo "compute scores:"; call POST /productivity/scores/compute '{"from":"2026-01-01T00:00:00Z","to":"2027-01-01T00:00:00Z","cycle":"hardening-demo"}' | head -c 300; echo

step "Apply docker/hardening/harden.sql as the owner"
docker exec -i athena-db psql -U athena -d athena_dev -v app_password=$APPPW -f - < docker/hardening/harden.sql 2>&1 | tail -12

step "Phase 2: backend restarted as the non-owner role athena_app (ddl-auto=none)"
$CH up -d --force-recreate backend >/dev/null 2>&1; wait_up || exit 1; login
echo "whoami (from the database):"; psql_app "select current_user, (select rolsuper from pg_roles where rolname=current_user) as superuser"
echo "application keeps working: push 3 new events, recompute, checkpoint, verify chain"
call POST /eoffice/events '{"events":[{"eventId":"hard-1","type":"FILE_RECEIVED","fileNumber":"HARD-1","employeeCode":"EMP-001","occurredAt":"2026-03-02T09:00:00Z","subject":"s","category":"GENERAL"},{"eventId":"hard-2","type":"FILE_NOTED","fileNumber":"HARD-1","employeeCode":"EMP-001","occurredAt":"2026-03-02T10:00:00Z"},{"eventId":"hard-3","type":"FILE_DISPOSED","fileNumber":"HARD-1","employeeCode":"EMP-001","occurredAt":"2026-03-03T10:00:00Z"}]}' | head -c 400; echo
call POST /productivity/scores/compute '{"from":"2026-01-01T00:00:00Z","to":"2027-01-01T00:00:00Z","cycle":"hardening-demo"}' | head -c 300; echo
call POST /audit/checkpoints | head -c 400; echo
echo "audit verify:"; call GET /audit/verify | head -c 400; echo

step "As athena_app: tampering attempts on append-only tables"
for q in "UPDATE audit_logs SET details='{}' WHERE seq=1" "DELETE FROM audit_logs WHERE seq=1" "TRUNCATE audit_logs" \
         "UPDATE audit_checkpoints SET head_hash='x'" "UPDATE eoffice_events SET occurred_at = occurred_at - interval '1 day'" \
         "DELETE FROM eoffice_events" "UPDATE rule_set_versions SET rules_json='[]'" "UPDATE score_weight_sets SET w_goal=0.9"; do
  echo "> $q"; psql_app "$q"
done
echo "> reads and inserts still work:"; psql_app "select count(*) as audit_rows from audit_logs"
psql_app "update audit_chain_head set last_seq = last_seq where id = 1"

step "As athena_app: scores are NOT append-only (they are recomputed); tampering is caught by recomputation instead"
SID=$(call GET "/productivity/scores?userId=1" | jq_ "d['data'][0]['id']" 2>/dev/null || echo "")
if [ -n "$SID" ]; then
  echo "score id $SID, verify before:"; call GET /productivity/scores/$SID/verify | python3 -c "import sys,json; d=json.load(sys.stdin)['data']; print(d['verdict'], d['findings'])"
  psql_app "update productivity_scores set overall = 99.9 where id = $SID"
  echo "verify after the UPDATE:"; call GET /productivity/scores/$SID/verify | python3 -c "import sys,json; d=json.load(sys.stdin)['data']; print(d['verdict'], [f['code'] for f in d['findings']])"
fi

step "As the OWNER (athena): the trigger blocks UPDATE, but the owner can disable it (documented limit)"
psql_owner "UPDATE audit_logs SET details='{\"forged\":true}' WHERE seq=1"
psql_owner "ALTER TABLE audit_logs DISABLE TRIGGER audit_logs_append_only"
psql_owner "UPDATE audit_logs SET details='{\"forged\":true}' WHERE seq=1"
echo "audit verify after the owner's forgery:"; call GET /audit/verify | head -c 500; echo
echo "checkpoint verification after the (un-rehashed) forgery:"
call POST /audit/checkpoints/verify | head -c 600; echo
step "teardown"; $C down -v >/dev/null 2>&1; echo done
