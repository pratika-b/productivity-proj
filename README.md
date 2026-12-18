# Athena — e-Office Productivity & Employee Engagement Platform

Backend for goal/OKR management, e-Office event ingestion, explainable productivity scoring, advisory alerts,
a tamper-evident audit log and anonymity-preserving engagement surveys.
See [CONTEXT.md](./CONTEXT.md) for project state, [docs/PATENT_NOTES.md](./docs/PATENT_NOTES.md) for an honest
implemented / not-implemented inventory, and [docs/evidence/RESULTS.md](./docs/evidence/RESULTS.md) for benchmark results.

> The React frontend is still mostly the Phase-1 scaffold. The only new UI is a **score provenance page**
> (`/productivity/provenance`: score → components → contributing events → recompute & verify → who held the file); everything else
> is exposed as REST APIs (Swagger UI at `/api/swagger-ui.html`).

## What is implemented

| Area | Behaviour | Where |
|---|---|---|
| Goals / OKRs | Cascade ORGANIZATION → DEPARTMENT → TEAM → INDIVIDUAL. A parent must be exactly one level up **and inside the child's enclosing scope** (a team goal's team must belong to the parent's department; an individual goal's owner must be in the parent's team). Key results (`PERCENTAGE/NUMBER/BOOLEAN/CURRENCY`), tasks. Progress is computed server-side (KR = current/target; goal = weighted KRs, or mean of active children) and rolled up. Goals are **cancelled, never deleted** (cascades to descendants; no DELETE endpoint). | `goal/` |
| e-Office adapter | `EOfficeAdapter` interface; `MockEOfficeAdapter` serves a JSON fixture (with deliberate duplicates) plus programmatically published events. `ApiEOfficeAdapter` is **not** implemented. | `eoffice/` |
| Ingestion | Events `FILE_RECEIVED / NOTED / FORWARDED / DISPOSED`. Idempotent on the source event id (pre-check + unique constraint + retry on race). Each event is linked to employee (by employee code), work item (file number) and key result (ordered rule engine; the matching rule id is stored). | `eoffice/IngestionService`, `LinkingRuleEngine` |
| Productivity score | `0.40·goal achievement + 0.25·timeliness + 0.20·quality + 0.15·workload`. Weights are configurable (versioned, must sum to 1) and renormalised over components that have data; every component and the applied weights are stored; every score is traceable to the events / work items / tasks / goals behind it. | `productivity/` |
| Alerts | Rule-based (`SCORE_DROP`, `COMPONENT_DROP_*`, `LOW_SCORE`, `OVERLOAD`), each with a numeric explanation. Advisory only: alerts can be read and acknowledged, nothing else. | `alert/` |
| Audit | SHA-256 hash chain (`seq`, `prev_hash`, `hash`), appended under a row lock in the caller's transaction. `GET /api/audit/verify` recomputes the chain and reports the first broken sequence number. | `audit/` |
| Surveys | Likert-5 pulse surveys. Answers are stored under a random id with only a department/team snapshot (no user id, no timestamp), separate from the one-response-per-user table. Groups below the minimum size (default 5, can be raised, never lowered) return no aggregate and no count; a lone suppressed sibling also suppresses the smallest remaining sibling (complementary suppression). | `engagement/` |
| Movement replay | A file's movement history is rebuilt from its events (`MovementReplay`, pure and order-independent); each holder is credited the time they held it (timeliness is dwell-weighted, open items are attributed to the holder at period end) instead of crediting the current assignee. `GET /eoffice/work-items/{id}/movement`. | `eoffice/replay/`, `productivity/ScoreCalculator` |
| Verifiable scores | `ScoreCalculator.calculate` is a pure function of (event log slice, rule-set version, weight version, goal/task snapshot, period). Each score stores the rule-set version, ingest cutoff, an inputs hash, an events hash (per-event digests) and a result hash. `GET /productivity/scores/{id}/verify` recomputes it and reports tampering (modified / deleted / back-dated events, edited score row, edited weights or rule snapshot); late-arriving events are reported as *stale*, not tampering. | `productivity/ScoreVerifier`, `ScoreProvenance`, `eoffice/RuleSetService` |
| Bitemporal events | `occurredAt` = valid time (when it happened in e-Office), `ingestedAt` = transaction time. Late / out-of-order events are handled by replay; after ingestion only the scores that can have changed are recomputed (`ScoreService.rescoreAffected`, `app.scoring.rescore-on-ingest`). | `eoffice/IngestPipeline`, `productivity/ScoreService` |
| Audit checkpoints | Ed25519-signed (seq, head hash) checkpoints (`POST /audit/checkpoints`, `GET /audit/checkpoints/export`, `POST /audit/checkpoints/verify`, optional scheduler + off-box `audit-checkpoints.jsonl`). A chain rewritten with every hash recomputed passes `/audit/verify` but fails against a checkpoint taken earlier. Plus `docker/hardening/harden.sql` (non-owner runtime role without UPDATE/DELETE/TRUNCATE on audit and input tables + triggers) and `docker-compose.hardened.yml`. | `audit/`, `docker/hardening/` |
| Baseline alert | `BASELINE_DEVIATION`: overall score ≥ 2 sd below the employee's **own** mean of up to 6 earlier periods (≥ 3 required, sd floored at 3 points). | `alert/AlertService` |
| CSV import | `POST /eoffice/import/csv` for an e-Office-style movement report. **The column layout is assumed** — see [docs/EOFFICE_CSV_FORMAT.md](./docs/EOFFICE_CSV_FORMAT.md). | `eoffice/CsvMovementImporter` |
| Benchmarks | Seeder, latency client, injected-drop detection (fixed thresholds vs per-employee baseline), dwell-attribution experiment (replay vs current-assignee), late-event experiment (incremental vs full recompute). | `bench/`, `scripts/`, `docs/evidence/` |

## Quick start (Docker Compose)

```bash
cp .env.example .env            # defaults are fine for local use
docker compose up -d --build    # db + backend + frontend
curl localhost:8080/api/health/ping
```

If `docker build` cannot reach Maven Central (egress-restricted sandbox/CI) build the jar on the host and use the override:

```bash
(cd backend && mvn -B -DskipTests package)
docker compose -f docker-compose.yml -f docker-compose.prebuilt.yml up -d db backend
```

The `dev` profile seeds four users (password `Admin@123`: `admin@athena.dev`, `depthead@athena.dev`, `teamhead@athena.dev`,
`employee@athena.dev`) and a demo department/team/goal cascade with two e-Office linking rules, so the bundled mock feed links end-to-end:

```bash
TOKEN=$(curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"admin@athena.dev","password":"Admin@123"}' | python3 -c 'import sys,json;print(json.load(sys.stdin)["data"]["accessToken"])')
curl -s -X POST localhost:8080/api/eoffice/sync -H "Authorization: Bearer $TOKEN"        # ingest the mock feed (run it twice: 2nd run accepts 0)
curl -s -X POST localhost:8080/api/productivity/scores/compute -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"from":"2026-09-01T00:00:00Z","to":"2026-10-01T00:00:00Z","cycle":"2026-09"}'
curl -s localhost:8080/api/audit/verify -H "Authorization: Bearer $TOKEN"
```

## Tests

```bash
cd backend && mvn test           # integration tests run on in-memory H2 (PostgreSQL mode), profile "test"
```

Tests also cover movement replay (order independence, per-holder dwell), score verification (modified / deleted / back-dated event, edited row,
edited weights, edited rule snapshot, stale events), incremental rescoring equal to full recompute, signed audit checkpoints (consistent chain rewrite and tail truncation are
caught by the checkpoint but not by `/audit/verify`), the baseline alert rule, the CSV importer, and small runs of the three benchmark experiments.

Tests cover: goal cascade/scope/server-side progress/cancel-not-delete, idempotent ingestion (incl. concurrent duplicate batches
and out-of-order delivery), rule engine, hand-computed score values, weight validation, trace endpoint, alerts (explanations,
advisory-only), audit-chain tamper detection (altered row, deleted row, truncated tail, concurrent appends), survey suppression and
anonymity, and a small-scale run of the detection experiment. Tests run on H2, **not** PostgreSQL; PostgreSQL is exercised by the compose stack and the benchmarks.

## Benchmarks

```bash
scripts/run_benchmarks.sh        # fresh stack per size (1,000 and 10,000 employees); writes docs/evidence/*.json and RESULTS.md
scripts/verify_db_hardening.sh   # Postgres: non-owner role, append-only tables; transcript in docs/evidence/db-hardening.txt
```

Results, methodology and caveats: [docs/evidence/RESULTS.md](./docs/evidence/RESULTS.md). Benchmark endpoints (`/api/bench/*`) exist only
when `BENCH_ENABLED=true`; never enable that outside a throw-away environment.

## API overview (all under `/api`, JWT bearer unless noted)

| Method & path | Notes |
|---|---|
| `POST /auth/login`, `/auth/refresh`, `GET /auth/me` | public / existing |
| `POST /org/departments`, `/org/teams`, `PUT /org/assignments`; `GET /org/departments`, `/org/teams` | ADMIN to write |
| `POST /goals`, `GET /goals`, `GET /goals/{id}`, `GET /goals/{id}/tree`, `POST /goals/{id}/cancel` | no DELETE |
| `POST/GET /goals/{id}/key-results`, `PUT /key-results/{id}/value`, `POST/GET /key-results/{id}/tasks`, `PUT /tasks/{id}/status` | progress is read-only |
| `POST /eoffice/sync`, `POST /eoffice/events`, `POST/GET /eoffice/rules` | ADMIN |
| `GET /eoffice/events?employeeId=`, `GET /eoffice/work-items?assigneeId=` | self or ADMIN |
| `GET/PUT /productivity/weights`, `POST /productivity/scores/compute` | PUT/POST ADMIN |
| `GET /productivity/scores`, `/scores/{id}`, `/scores/{id}/trace` | self, or head of the employee's unit, or ADMIN |
| `GET /alerts`, `POST /alerts/{id}/acknowledge` | same visibility rule |
| `GET /productivity/scores/{id}/verify` | recompute from the event log; same visibility as the score |
| `GET /eoffice/work-items/{id}/movement` | replayed holders of a file; ADMIN or an involved employee |
| `POST /eoffice/import/csv?dryRun=&strict=` | ADMIN; `text/csv` body; **assumed format** |
| `GET /audit/verify`, `GET /audit` | ADMIN |
| `POST /audit/checkpoints`, `GET /audit/checkpoints/export`, `POST /audit/checkpoints/verify` | ADMIN; signed head checkpoints |
| `POST /surveys`, `GET /surveys`, `POST /surveys/{id}/responses`, `GET /surveys/{id}/results?groupBy=ORGANIZATION\|DEPARTMENT\|TEAM` | results: heads/ADMIN, scoped |

## Known limitations

The stock `backend/Dockerfile` build and the frontend image were **not** verified in the authoring environment (its container network could not reach Maven Central / npm); the stack was run with `docker-compose.prebuilt.yml`. No database migrations (schema comes from Hibernate `ddl-auto: update` in `dev`; the `prod` profile uses `validate` and would need a
schema provisioned first). No real e-Office API adapter, and the CSV layout is a documented guess. UI only for score provenance. See [docs/PATENT_NOTES.md](./docs/PATENT_NOTES.md).

## Contributing

1. Branch from `main`; follow the package structure in `CONTEXT.md`.
2. All API responses use `ApiResponse<T>` / `ApiError`. 3. Secrets live in `.env`, never in code.
