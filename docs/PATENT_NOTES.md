# Patent-hardening notes: implemented vs not implemented

> Engineering inventory only. This is **not legal advice**, and no prior-art search has been performed. "Implemented" means
> code exists and the stated checks passed in the environment where they were run; it does not mean novel or patentable.

Branch `patent-hardening`. Backend tests: 48 passing (`mvn test`, H2 in PostgreSQL mode). Compose stack (Postgres 16) was run with
`docker-compose.prebuilt.yml`; benchmarks in [evidence/RESULTS.md](./evidence/RESULTS.md) were produced at commit `497f664` plus the benchmark
scripts/compose edits committed straight afterwards (no backend source changes between the run and the final tests).

## Implemented

| # | Capability | Mechanism (code) | Evidence |
|---|---|---|---|
| 1 | Goal cascade with enclosing-scope rule | `GoalService.create`: parent level must equal `level.parentLevel()`; TEAM's team must be in the parent's department; INDIVIDUAL's owner must be in the parent's team; parent must be ACTIVE; role scope checks | `GoalCascadeTest` |
| 1 | Key results, tasks, server-side progress | `KeyResult.computeProgress`, `GoalService.recompute` (weighted KRs for leaves, mean of ACTIVE children otherwise; clamps at 100; client `progress` fields ignored); task `completedAt` set by server | `GoalCascadeTest` |
| 1 | Cancel, never delete | `POST /goals/{id}/cancel` (reason required, cascades to descendants, excluded from roll-ups, read-only afterwards); no DELETE mapping (405 asserted) | `GoalCascadeTest.goalsAreCancelledNeverDeleted` |
| 2 | e-Office adapter interface + mock feed | `EOfficeAdapter`, `MockEOfficeAdapter`, `mock/eoffice_sample.json` | `IngestionTest.mockAdapterFixtureSyncIsIdempotent` |
| 2 | Idempotent ingestion | `IngestionService`: in-batch de-dup, DB pre-check, unique `external_id`, one retry on constraint race; disposal increments a KR at most once per file | `IngestionTest` (duplicates, redelivery under a new id, 6-thread race on H2, out-of-order) ; compose smoke: 2nd `/eoffice/sync` accepted 0 of 11 |
| 2 | Rule-based linking to employee / work item / key result | `LinkingRuleEngine` (priority order, first match, all conditions must match); matching `rule_id`, `key_result_id`, `employee_id`, `work_item_id` stored on each event, plus `link_status` FULL/PARTIAL/UNLINKED | `IngestionTest`, `LinkingRuleEngineTest` |
| 3 | Score = 0.40 goal + 0.25 timeliness + 0.20 quality + 0.15 workload | `ScoreService`; weights versioned in `score_weight_sets`, validated to sum to 1; all four components + applied weights stored on `productivity_scores` | `ProductivityScoreTest` (hand-computed 68.75 and 82.5 cases) |
| 3 | Traceability | `score_sources` rows (EVENT / WORK_ITEM / TASK / GOAL) per component; `GET /productivity/scores/{id}/trace` resolves them to the underlying records | `ProductivityScoreTest.everyScoreIsTraceableToItsSourceEvents` |
| 4 | Rule-based explained advisory alerts | `AlertService`: SCORE_DROP, COMPONENT_DROP_*, LOW_SCORE, OVERLOAD; explanation quotes the numbers and thresholds; `advisory` always true; only read + acknowledge endpoints | `AlertTest` |
| 5 | Hash-chained audit log + verify | `AuditService`: gap-free `seq` under a head-row lock, `hash = SHA-256(seq, prev_hash, time, actor, action, entity, details)`; `GET /audit/verify` reports first invalid seq and reason | `AuditChainTest` (alter, delete, tail truncation, 8-thread appends); also run by hand against Postgres: SQL `UPDATE` → `valid:false`, firstInvalidSeq 3; restored → `valid:true` |
| 6 | Surveys with small-group suppression | `EngagementService`: primary suppression below `max(survey min, 5)`; complementary suppression of the smallest sibling when exactly one sibling is hidden; answers carry no user id/timestamp; participation table separate | `EngagementTest` |
| 7 | Detection benchmark | `bench/DetectionExperiment` + `scripts/bench_detection.py`: 3 seeds × (5 injected magnitudes + control) × 500 employees | `docs/evidence/detection-seed*.json`, `RESULTS.md` |
| 7 | Latency at 1,000 and 10,000 employees | `bench/BenchSeeder` + `scripts/bench_latency.py` | `docs/evidence/latency-*.json`, `RESULTS.md` |

Also fixed while testing: `AccessDeniedException` from `@PreAuthorize` was returned as HTTP 500 by the scaffold's catch-all handler (now 403).

## Not implemented / known gaps

**Scope not built**
- `ApiEOfficeAdapter` (real e-Office integration). Only the mock exists; real field names and delivery semantics are unknown.
- From `docs/system-design.md`: weekly check-ins, progress snapshots (time-series), notifications, dashboards, PDF/CSV reports, team/department benchmarking views, survey free-text questions (omitted on purpose: free text can identify people), goal statuses DRAFT / COMPLETED / OVERDUE (only ACTIVE / CANCELLED), password reset, user CRUD endpoints.
- No frontend for any of the above.
- No database migrations. Dev uses Hibernate `ddl-auto: update`; the `prod` profile (`validate`) needs a schema provisioned first.

**Weaknesses of what was built**
- *Audit chain is tamper-**evident**, not tamper-proof.* Someone with write access to the database who recomputes every hash **and** the head row defeats `verify`; there is no external anchoring of the head hash, no DB triggers/revoked UPDATE/DELETE rights, and no signing. Not every action is audited (login, reads and seed-user creation are not). `verify` walks the whole chain (O(n)).
- *Quality component is a proxy*: a disposed file "passes" if it was noted at least once and forwarded at most 3 times. It is not a human or outcome-based quality judgement.
- *Workload / timeliness approximations*: a file is attributed to its **current** assignee (forward history is not replayed); an overdue open file is counted late in every period in which it is still open, and again when finally disposed.
- *Goal-achievement is a snapshot of current goal progress*, not progress within the period (no snapshots table), so the detection experiment does not exercise that component.
- *Alert thresholds are untuned defaults* (15 / 25 / 50 / 60 points). The detection benchmark shows the trade-off; it does not validate them on real data.
- *Survey disclosure control is limited*: it does not defend against differencing across repeated or overlapping surveys, small changes between result pulls while a survey is open, or an attacker who already knows who responded.
- *Access control is uneven*: scores, alerts, survey results, e-Office events and goal mutations are scoped by role; goal/org/survey **reads** are open to any authenticated user (OKRs are meant to be transparent, but this is a policy choice not yet reviewed).
- *Auth scaffold is pre-existing and unreviewed*: default JWT secret in `application.yml`, no rate limiting/lockout.

**Not verified in the authoring environment**
- The stock `backend/Dockerfile` build and the frontend image: `docker build` there cannot reach Maven Central/npm. The stack was run via `docker-compose.prebuilt.yml` (host-built jar in `eclipse-temurin:17-jre-alpine`). The frontend `5173:80` port-mapping fix is by inspection of its nginx config only.
- Concurrency tests (parallel ingestion, parallel audit appends) ran on H2, not PostgreSQL. PostgreSQL saw the benchmark workloads (including concurrent POSTs with 0 errors) but no dedicated race test.
- The Postgres container used `postgres:16-alpine` with default settings; no tuning, backups or HA were considered.

**About the benchmark numbers**
- Everything is synthetic; real e-Office behaviour is unknown, so detection precision/recall on real data is **unknown**.
- Latency came from one machine (4 CPUs, 16 GB) with client, backend and database all local, SQL logging off, pool size 5. It is not a capacity claim.
- Benchmark users/goals/KRs are written directly through repositories (not via HTTP) for seeding speed; events, scores and survey responses use the production code paths.
