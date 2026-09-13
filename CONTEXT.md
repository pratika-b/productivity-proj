# 📋 PROJECT CONTEXT — e-Office Productivity & Employee Engagement Platform

> **Last Updated:** 2026-09-13  
> **Last Updated By:** Antigravity AI  
> **Status:** 🟢 Phase 1 complete — project foundation scaffolded  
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
│   └── api-collection.json      ← Postman/Insomnia collection
└── README.md
```

---

## 📋 Core Modules (15 total)

| # | Module | Status |
|---|--------|--------|
| 1 | Authentication | ⬜ Not started |
| 2 | User & Role Management | ⬜ Not started |
| 3 | Organization Hierarchy | ⬜ Not started |
| 4 | Goal / OKR Management | ⬜ Not started |
| 5 | Key Results | ⬜ Not started |
| 6 | Task Management | ⬜ Not started |
| 7 | Progress Tracking (Check-ins) | ⬜ Not started |
| 8 | Productivity Calculation | ⬜ Not started |
| 9 | Benchmarking | ⬜ Not started |
| 10 | Employee Engagement (Surveys) | ⬜ Not started |
| 11 | Notifications | ⬜ Not started |
| 12 | Analytics Dashboards | ⬜ Not started |
| 13 | e-Office Integration Layer | ⬜ Not started |
| 14 | Reports | ⬜ Not started |
| 15 | Audit Logs | ⬜ Not started |

**Module status key:** ⬜ Not started | 🟡 In progress | 🟢 Complete | 🔴 Blocked

---

## 🚦 Phase Tracker

| Phase | Description | Status |
|-------|-------------|--------|
| **Phase 0** | System design & planning | 🟢 Complete |
| **Phase 1** | Foundation — Docker, Spring Boot scaffold, Vite scaffold, DB schema | 🟢 Complete |
| **Phase 2** | Core — Auth, User, Organization modules | ⬜ Not started |
| **Phase 3** | OKR Engine — Goals, Key Results, Tasks | ⬜ Not started |
| **Phase 4** | Tracking & Scoring — Check-ins, Productivity, Benchmarking | ⬜ Not started |
| **Phase 5** | Engagement & Analytics — Surveys, Notifications, Dashboards, Reports | ⬜ Not started |
| **Phase 6** | Integration & Audit — e-Office adapter, Audit logs | ⬜ Not started |
| **Phase 7** | Polish — Seed data, Swagger UI, Frontend pages, Demo | ⬜ Not started |

---

## ❓ Open Questions (must be resolved before implementation)

> These decisions affect architecture. Do NOT implement until all are answered.

| # | Question | Status | Decision |
|---|----------|--------|----------|
| Q1 | **Productivity cycle** — quarterly (Q1–Q4) or configurable (monthly/quarterly/half-yearly)? | ⬜ Unanswered | — |
| Q2 | **Tailwind version** — v3 (stable) or v4 (latest, CSS-first config)? | ⬜ Unanswered | — |
| Q3 | **e-Office mock data** — realistic NIC field names or simplified? | ⬜ Unanswered | — |
| Q4 | **PDF reports** — required for MVP or CSV-only to reduce scope? | ⬜ Unanswered | — |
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
Score = (GoalCompletion × 0.35) + (TaskCompletion × 0.30) + (Timeliness × 0.20) + (CheckInConsistency × 0.15)
```
- Weights are ADMIN-configurable and stored in `score_configs`
- Scores are fully transparent to each employee
- Ranges: 85–100 Excellent | 70–84 Good | 50–69 Needs Improvement | 0–49 At Risk

### Goal Cascade Rules
- Every goal except Organization level must have a `parent_goal_id`
- Level hierarchy strictly enforced: Org → Dept → Team → Individual
- Progress rolls up automatically from KRs → Goals → Parent goals

### Engagement Score Privacy
- `respondent_id` stored only for deduplication; never exposed in reports
- Minimum 5 responses before results become visible (anti de-anonymization)
- Scores normalized to 0–100 for dashboards

### e-Office Integration
- Uses Adapter pattern: `EOfficeAdapter` interface with `MockEOfficeAdapter` (MVP) and `ApiEOfficeAdapter` (production)
- Mock data ships as JSON in `backend/src/main/resources/mock/eoffice_sample.json`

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
| `backend/src/main/resources/db/migration/` | Flyway SQL migrations |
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
├── productivity/  → Score calculation, Config
├── benchmark/     → Aggregation, Comparison
├── engagement/    → Surveys, Responses
├── notification/  → In-app notifications
├── dashboard/     → Role-based aggregated views
├── report/        → PDF/CSV export
├── eoffice/       → e-Office integration adapter
├── audit/         → Immutable event logs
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
