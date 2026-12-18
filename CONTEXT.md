# 📋 PROJECT CONTEXT — e-Office Productivity & Employee Engagement Platform

> **Last Updated:** 2026-12-18  
> **Last Updated By:** Claude (branch `patent-hardening`)  
> **Status:** 🟡 Backend feature set for goals, e-Office ingestion, scoring, alerts, audit and surveys implemented and tested; frontend still Phase-1 scaffold  
> **Conversation ID:** `a9c6e97a-fcb5-4ad7-a3a7-9301b148e82c`

---

## ⚠️ HOW TO USE THIS FILE

This file is the **single source of truth** for the project state.  
If you are an AI or developer resuming this project:

1. Read this file **top to bottom** before doing anything.
2. Check the **Current Status** and **Phase Tracker** sections.
3. Look at **Open Questions** — do not implement decisions that have not been answered.
4. Read the **Design Document** at `docs/system-design.md` for full technical detail.
5. Update this file **after every meaningful change** to the codebase.

---

## 🎯 Project Overview

| Field | Value |
|-------|-------|
| **Project Name** | e-Office Productivity & Employee Engagement Platform |
| **Working Name / Codename** | Athena |
| **Type** | Final-year college project + Government e-Office integration |
| **Purpose** | Goal/OKR management, productivity scoring, engagement tracking — integrated with India's government e-Office platform. NOT employee surveillance. |
| **Workspace Root** | `/Users/pratika/Developer/Athena` |

### Goal Summary
1. Cascade organizational goals to teams and individuals (OKR methodology)
2. Define measurable objectives and Key Results
3. Track progress transparently
4. Calculate explainable productivity scores
5. Identify bottlenecks and workload issues
6. Measure employee engagement via pulse surveys
7. Provide actionable analytics to managers
8. Consume data from e-Office platform via APIs (future)

---

## 👥 User Roles

| Role | Capabilities |
|------|-------------|
| `ADMIN` | Full access — manage org, users, goals, reports, audit |
| `DEPARTMENT_HEAD` | Manage department goals, teams, surveys, benchmarks |
| `TEAM_HEAD` | Manage team goals, assign tasks, review check-ins |
| `EMPLOYEE` | Manage own goals/KRs, update tasks, submit check-ins, respond to surveys |

---

## 🏗️ Tech Stack

| Layer | Technology |
|-------|-----------|
| Frontend | React + TypeScript + Vite + Tailwind CSS |
| Backend | Java 17 + Spring Boot 3 |
| Database | PostgreSQL |
| ORM | Spring Data JPA (Hibernate) |
| Auth | Spring Security + JWT (access 30 min / refresh 7 days) |
| API | REST + JSON |
| API Docs | Swagger / OpenAPI (Springdoc) |
| Charts | Recharts |
| State (FE) | React Context (auth) + TanStack Query (server state) |
| Reports | Apache POI (Excel) + iText/OpenPDF (PDF) |
| Deployment | Docker + Docker Compose |

---

## 📦 Repository Structure

```
Athena/                          ← workspace root
├── CONTEXT.md                   ← THIS FILE
├── backend/                     ← Spring Boot application
├── frontend/                    ← React application
├── docker-compose.yml           ← Full-stack orchestration
├── .env.example                 ← Environment variable template
├── docs/
│   ├── system-design.md         ← Full design document (canonical)
│   ├── PATENT_NOTES.md          ← implemented vs not implemented
│   └── evidence/                ← benchmark raw JSON + RESULTS.md
├── scripts/                     ← benchmark drivers (run_benchmarks.sh, bench_*.py)
├── docker-compose.prebuilt.yml  ← run a host-built jar when docker build can't reach Maven Central
└── README.md
```

---

## 📋 Core Modules (15 total)

| # | Module | Status |
|---|--------|--------|
| 1 | Authentication | 🟢 Complete (pre-existing) |
| 2 | User & Role Management | ⬜ Not started (no user CRUD) |
| 3 | Organization Hierarchy | 🟡 Departments/teams/assignment only |
| 4 | Goal / OKR Management | 🟢 Complete |
| 5 | Key Results | 🟢 Complete |
| 6 | Task Management | 🟢 Complete |
| 7 | Progress Tracking (Check-ins) | ⬜ Not started (no check-ins/snapshots) |
| 8 | Productivity Calculation | 🟢 Complete |
| 9 | Benchmarking | ⬜ Not started (see `bench/` for performance benchmarks, a different thing) |
| 10 | Employee Engagement (Surveys) | 🟢 Complete (Likert only) |
| 11 | Notifications | ⬜ Not started |
| 12 | Analytics Dashboards | ⬜ Not started |
| 13 | e-Office Integration Layer | 🟡 Adapter interface + mock only |
| 14 | Reports | ⬜ Not started |
| 15 | Audit Logs | 🟢 Complete (hash-chained) |

**Module status key:** ⬜ Not started | 🟡 In progress | 🟢 Complete | 🔴 Blocked

---

## 🚦 Phase Tracker

| Phase | Description | Status |
|-------|-------------|--------|
| **Phase 0** | System design & planning | 🟢 Complete |
| **Phase 1** | Foundation — Docker, Spring Boot scaffold, Vite scaffold, DB schema | 🟢 Complete |
| **Phase 2** | Core — Auth, User, Organization modules | 🟡 Auth + minimal organization done; user CRUD not started |
| **Phase 3** | OKR Engine — Goals, Key Results, Tasks | 🟢 Complete (backend) |
| **Phase 4** | Tracking & Scoring — Check-ins, Productivity, Benchmarking | 🟡 Productivity score + alerts done; check-ins, team benchmarking not started |
| **Phase 5** | Engagement & Analytics — Surveys, Notifications, Dashboards, Reports | 🟡 Surveys done; notifications, dashboards, reports not started |
| **Phase 6** | Integration & Audit — e-Office adapter, Audit logs | 🟢 Mock adapter + audit chain done; real API adapter not implemented |
| **Phase 7** | Polish — Seed data, Swagger UI, Frontend pages, Demo | ⬜ Not started |

---

## ❓ Open Questions (must be resolved before implementation)

> These decisions affect architecture. Q1 and Q3 were resolved implicitly by the `patent-hardening` work (see Decision column); Q2, Q4, Q5 remain open.

| # | Question | Status | Decision |
|---|----------|--------|----------|
| Q1 | **Productivity cycle** — quarterly (Q1–Q4) or configurable (monthly/quarterly/half-yearly)? | 🟡 Decided in code | Scores are computed for any `[from, to)` period with a free-text cycle label |
| Q2 | **Tailwind version** — v3 (stable) or v4 (latest, CSS-first config)? | ⬜ Unanswered | — |
| Q3 | **e-Office mock data** — realistic NIC field names or simplified? | 🟡 Decided in code | Simplified field names (`eventId, type, fileNumber, employeeCode, occurredAt…`); real NIC schema unknown |
| Q4 | **PDF reports** — required for MVP or CSV-only to reduce scope? | ⬜ Unanswered | No reports implemented |
| Q5 | **Email / SMTP** — real SMTP for password reset or console-log only for MVP? | ⬜ Unanswered | — |

---

## 🗄️ Database Entities (18 tables)

| Entity / Table | Description |
|----------------|-------------|
| `users` | All users, roles, and credentials |
| `departments` | Organization departments |
| `teams` | Teams within departments |
| `team_memberships` | User ↔ Team join table |
| `goals` | Goals at all levels (self-referencing for cascade) |
| `key_results` | Measurable outcomes under goals |
| `tasks` | Actionable work items under key results |
| `check_ins` | Weekly progress check-ins by employees |
| `check_in_items` | Per-KR updates within a check-in |
| `progress_snapshots` | Time-series progress history |
| `productivity_scores` | Per-user per-cycle scores |
| `score_configs` | Configurable weights for score components |
| `surveys` | Engagement survey definitions |
| `survey_questions` | Questions within surveys |
| `survey_responses` | Anonymous employee responses |
| `notifications` | In-app notification inbox |
| `eoffice_file_records` | Ingested records from e-Office |
| `audit_logs` | Immutable event log |

---

## 🔑 Key Design Decisions

### Productivity Score Formula
```
Score = 0.40·GoalAchievement + 0.25·Timeliness + 0.20·Quality + 0.15·Workload      (each component 0–100)
```
- Weights are ADMIN-configurable (`PUT /productivity/weights`), versioned in `score_weight_sets`, must sum to 1.0, and are renormalised over components that have data in the period (the applied weights are stored on each score)
- GoalAchievement = mean progress of the employee's non-cancelled individual goals overlapping the period
- Timeliness = share of items due in the period handled on time (disposed files, open overdue files, tasks)
- Quality = share of disposed files noted ≥ 1 time and forwarded ≤ 3 times (a proxy — see `docs/PATENT_NOTES.md`)
- Workload = 100 if open items ≤ capacity (default 15), else 100·capacity/open
- Every score stores its four components and links to its source records (`score_sources`), exposed at `GET /productivity/scores/{id}/trace`
- Bands (from the original design): 85–100 Excellent | 70–84 Good | 50–69 Needs Improvement | 0–49 At Risk — **not implemented in code**
- This replaces the earlier 0.35/0.30/0.20/0.15 formula (goal/task/timeliness/check-in), which was never implemented

### Goal Cascade Rules
- Every goal except Organization level must have a `parent_goal_id`
- Level hierarchy strictly enforced: Org → Dept → Team → Individual, and the parent must lie in the child's enclosing scope (same department / same team)
- Progress is computed server-side and rolls up from KRs → Goals → Parent goals; cancelled goals drop out of roll-ups
- Goals are never deleted: `POST /goals/{id}/cancel` (cascades to descendants)

### Engagement Score Privacy
- Responses are stored without any user reference (random submission id + department/team snapshot); a separate participation table enforces one response per user
- Minimum 5 responses (surveys may raise, never lower) before any aggregate or count is shown; complementary suppression hides the smallest sibling when exactly one sibling is hidden
- Scores normalized to 0–100 for dashboards

### e-Office Integration
- Uses Adapter pattern: `EOfficeAdapter` interface with `MockEOfficeAdapter` (MVP) and `ApiEOfficeAdapter` (production)
- Mock data ships as JSON in `backend/src/main/resources/mock/eoffice_sample.json`; `ApiEOfficeAdapter` is NOT implemented
- Ingestion is idempotent on the source event id; events are linked to employee / work item / key result by an ordered rule engine (`link_rules`)

### Architecture Style
- Modular monolith (not microservices) — appropriate for college project scale
- Stateless backend; horizontal scaling via Docker containers

---

## 📁 Key File Locations

| File | Purpose |
|------|---------|
| `CONTEXT.md` | This file — project state & handoff |
| `docs/system-design.md` | Full design document (canonical reference) |
| `backend/src/main/resources/application.yml` | Backend config |
| `backend/src/main/resources/mock/eoffice_sample.json` | Mock e-Office feed fixture |
| `docs/evidence/RESULTS.md` | Benchmark results (generated) |
| `docs/EOFFICE_CSV_FORMAT.md` | ASSUMED CSV layout for the movement-report importer |
| `docker/hardening/harden.sql`, `docker-compose.hardened.yml` | DB role / append-only hardening (Postgres) |
| `frontend/src/pages/ProvenancePage.tsx` | Score provenance UI |
| *(no Flyway migrations exist; schema is Hibernate-managed)* | |
| `frontend/src/api/axiosInstance.ts` | API client with JWT interceptors |
| `frontend/src/auth/AuthContext.tsx` | Global auth state |
| `docker-compose.yml` | Full-stack local run |
| `.env.example` | Environment variable template |

---

## 🧱 Backend Package Structure

```
com.athena.eoffice
├── auth/          → Login, JWT, Spring Security
├── user/          → User CRUD, roles, profile
├── organization/  → Department, Team, Membership
├── goal/          → Goals at all levels
├── keyresult/     → Key Results
├── task/          → Tasks
├── progress/      → Check-ins, Snapshots
├── productivity/  → Score calculation, weights, traceability
├── alert/         → Rule-based advisory alerts
├── bench/         → Benchmark seeder + detection experiment (only when app.bench.enabled=true)
├── engagement/    → Surveys, Responses
├── notification/  → In-app notifications
├── dashboard/     → Role-based aggregated views
├── report/        → PDF/CSV export
├── eoffice/       → Adapter interface, mock feed, idempotent ingestion (IngestPipeline), link rules + versioned rule sets, work items, CSV importer
│   └── replay/    → MovementReplay: per-file holder timeline rebuilt from events
├── audit/         → Hash-chained audit log + verify, signed checkpoints (AuditSigner/AuditCheckpointService)
└── common/        → DTOs, exceptions, utils
```

---

## 🌐 Frontend Page Map

```
/login                   → LoginPage
/dashboard               → Role-based dashboard (auto-redirects)
/goals                   → GoalListPage
/goals/:id               → GoalDetailPage
/goals/cascade           → GoalCascadePage (tree view)
/tasks                   → TaskListPage
/checkins                → CheckInHistoryPage
/checkins/new            → CheckInFormPage
/productivity/me         → MyProductivityPage
/productivity/team       → TeamProductivityPage
/benchmarks              → BenchmarkPage
/surveys                 → SurveyListPage
/surveys/:id/respond     → SurveyRespondPage
/surveys/:id/results     → SurveyResultsPage
/reports                 → ReportsPage
/notifications           → NotificationsPage
/admin/users             → UserListPage
/admin/departments       → DepartmentListPage
/admin/teams             → TeamListPage
/admin/org-tree          → OrgTreePage
/admin/score-config      → ScoreConfigPage
/admin/audit-logs        → AuditLogPage
```

---

## 🔄 How to Update This File

After each meaningful work session or checkpoint, update:

1. **Last Updated** (top of file) — date and who updated
2. **Core Modules table** — change status icons
3. **Phase Tracker table** — change status icons
4. **Open Questions table** — fill in decisions when answered
5. **Completed Work Log** section below — append entry (newest first)

---

## 📝 Completed Work Log

> Append entries here in reverse chronological order (newest first).

---

### 2026-12-18 — Patent-hardening round 2: e-Office-specific technical effects (branch `patent-hardening-2`)

**Done by:** Claude  
**Summary:**
- Movement replay (`eoffice/replay/MovementReplay`): per-holder dwell attribution from events; timeliness is dwell-weighted, open items attributed to the holder at period end; `GET /eoffice/work-items/{id}/movement`
- Verifiable recomputation: pure `ScoreCalculator`; scores store rule-set version, ingest cutoff, inputs/events/result hashes; `GET /productivity/scores/{id}/verify`; content-addressed `rule_set_versions`
- Bitemporal events (`occurredAt` vs `ingestedAt`), order-independent replay, incremental rescoring of only affected scores (`IngestPipeline`, `ScoreService.rescoreAffected`)
- Audit: Ed25519-signed checkpoints (+export/verify/scheduler), `docker/hardening/harden.sql` + `docker-compose.hardened.yml` (non-owner role, append-only tables)
- `BASELINE_DEVIATION` alert (per-employee history) evaluated against the fixed thresholds
- `POST /eoffice/import/csv` (ASSUMED format, `docs/EOFFICE_CSV_FORMAT.md`)
- Frontend: `ProvenancePage` (`/productivity/provenance`); fixed an unused import that broke `npm run build`
- Benchmarks regenerated: latency 1k/10k, detection (3 seeds), attribution, late events; DB-hardening transcript

**Verified (actually run):** `mvn test` 78 pass (H2); frontend `npm ci && npm run build`; compose stack on Postgres 16 for benchmarks and `scripts/verify_db_hardening.sh`; the 3-seed SCORE_DROP numbers reproduced exactly after the scoring refactor.  
**Not verified:** stock Dockerfiles; race tests on Postgres; the CSV layout against a real e-Office export (none available).  
**Caught during benchmarking:** a refactor had dropped `GET /eoffice/events` and `/work-items` (no test covered them; the latency run returned 404) — restored with a regression test.

---

### 2026-12-18 — Patent-hardening backend features (branch `patent-hardening`)

**Done by:** Claude  
**Summary:**
- Goals/OKRs with enclosing-scope cascade, key results, tasks, server-side progress roll-up, cancel-not-delete
- e-Office adapter interface + mock feed; idempotent ingestion; rule-engine linking of events to employee / work item / key result
- Productivity score 0.40/0.25/0.20/0.15 with configurable versioned weights, stored components, per-score source traceability
- Rule-based explained advisory alerts
- Hash-chained audit log with `GET /audit/verify`
- Engagement surveys with primary + complementary small-group suppression
- Benchmarks: 1,000 / 10,000-employee latency and injected-drop detection (synthetic data) → `docs/evidence/RESULTS.md`
- Fixed: `@PreAuthorize` denials returned 500 instead of 403
- New docs: `docs/PATENT_NOTES.md` (implemented vs not implemented, limitations)

**Verified (actually run):** `mvn test` — 48 tests pass on H2; compose stack (Postgres 16 + backend via `docker-compose.prebuilt.yml`) started, mock sync idempotent, audit tamper detected on Postgres, benchmarks run at 1,000 and 10,000 employees.  
**Not verified:** stock `backend/Dockerfile` build and frontend image (no Maven Central/npm from the build container); race tests on PostgreSQL.  
**Open:** frontend pages for all new APIs; real e-Office adapter; migrations; check-ins; notifications/reports.

---

### 2026-09-13 — Phase 1 Complete (Project Foundation)

**Done by:** Antigravity AI  
**Conversation:** `a9c6e97a-fcb5-4ad7-a3a7-9301b148e82c`  
**Summary:**
- Created Spring Boot 3.3 backend with Maven (`com.athena.eoffice`)
- Configured multi-profile `application.yml` (dev/prod) with externalized DB credentials
- Added PostgreSQL + Spring Data JPA/Hibernate
- Added Bean Validation (`spring-boot-starter-validation`)
- Added Lombok
- Added Springdoc OpenAPI 3 / Swagger UI
- Implemented `ApiResponse<T>` + `ApiError` standard response envelopes
- Implemented `GlobalExceptionHandler` (404/400/403/422/500)
- Created custom exceptions: `ResourceNotFoundException`, `BusinessException`, `ForbiddenException`
- Added CORS config, OpenAPI bean config
- Implemented `GET /api/health/ping` endpoint
- Created React + TypeScript + Vite frontend
- Configured Tailwind CSS v3 with custom design system (colors, fonts, shadows, animations)
- Configured React Router v6
- Created reusable UI components: `Button`, `Input`, `Card`, `Modal`, `Table`, `Loading`
- Created `AppLayout` (sidebar with grouped nav + top bar)
- Created placeholder pages: Dashboard, Goals, Tasks, Productivity, and all others
- Configured TanStack Query (server-state management)
- Created `axiosInstance.ts` with base URL and interceptor stubs
- Created `docker-compose.yml` (PostgreSQL 16, backend, frontend)
- Created multi-stage Dockerfiles for backend (Maven→JRE Alpine) and frontend (Node→Nginx)
- Created `.env.example`, `.gitignore`, `README.md`

**Verified:**
- ✅ Frontend builds (`npm run build`) — 1925 modules, 0 errors
- ✅ Backend starts (`mvn spring-boot:run`) — 1.6s startup on Java 17
- ✅ PostgreSQL connection confirmed (Actuator: `db.status=UP`)
- ✅ `/api/health/ping` returns `{success: true, message: "pong"}`
- ✅ Swagger UI loads at `http://localhost:8080/api/swagger-ui/index.html`

---

### 2026-09-13 — System Design Complete

**Done by:** Antigravity AI  
**Summary:**
- Created full system design document (`docs/system-design.md`)
- Defined 15 functional requirements with 50+ sub-requirements
- Defined 15 non-functional requirements
- Wrote 28+ user stories across all 4 roles
- Designed system architecture (modular monolith, Docker deployment)
- Designed 18 database entities with full column specs and ER diagram
- Designed 70+ REST API endpoints with access control
- Designed role/permission matrix
- Designed productivity score formula (4 components, configurable weights)
- Designed goal cascade rules and progress rollup
- Designed engagement survey scoring and privacy model
- Designed e-Office integration using adapter pattern
- Defined full folder structure for backend and frontend
- Created this `CONTEXT.md` file

**Pending:** Q1–Q5 still unanswered — resolve before Phase 2.

---

*End of CONTEXT.md — keep this file accurate and up to date.*
