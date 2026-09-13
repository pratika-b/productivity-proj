# e-Office Productivity & Employee Engagement Platform — System Design

> **Project type:** Final-year college project / Government e-Office integration
> **Date:** 2026-09-13
> **Status:** Design — awaiting approval before implementation

---

## 1. Functional Requirements

### FR-1 · Authentication & Authorization
| ID | Requirement |
|----|-------------|
| FR-1.1 | Users can register (admin-approved) and log in with email + password |
| FR-1.2 | JWT-based stateless authentication with access + refresh tokens |
| FR-1.3 | Role-based access control (ADMIN, DEPARTMENT_HEAD, TEAM_HEAD, EMPLOYEE) |
| FR-1.4 | Password reset via email link |
| FR-1.5 | Session expiry & token refresh |

### FR-2 · User & Role Management
| ID | Requirement |
|----|-------------|
| FR-2.1 | ADMIN can CRUD users and assign roles |
| FR-2.2 | ADMIN can assign users to departments and teams |
| FR-2.3 | Users can view and edit their own profile |
| FR-2.4 | ADMIN can activate / deactivate user accounts |

### FR-3 · Organization Hierarchy
| ID | Requirement |
|----|-------------|
| FR-3.1 | ADMIN can CRUD Departments |
| FR-3.2 | DEPARTMENT_HEAD / ADMIN can CRUD Teams within a Department |
| FR-3.3 | System enforces Org → Department → Team → Employee hierarchy |
| FR-3.4 | Tree view of the hierarchy is available to all authenticated users |

### FR-4 · Goal / OKR Management
| ID | Requirement |
|----|-------------|
| FR-4.1 | ADMIN can create Organization-level Goals |
| FR-4.2 | DEPARTMENT_HEAD can create Department Goals aligned to Org Goals |
| FR-4.3 | TEAM_HEAD can create Team Goals aligned to Department Goals |
| FR-4.4 | EMPLOYEE can create Individual Goals aligned to Team Goals |
| FR-4.5 | Each goal has: title, description, start date, due date, status, priority, progress % |
| FR-4.6 | Goal statuses: DRAFT → ACTIVE → COMPLETED / OVERDUE / CANCELLED |
| FR-4.7 | Goal cascade visualization (tree view) |

### FR-5 · Key Results
| ID | Requirement |
|----|-------------|
| FR-5.1 | Users can add Key Results under their goals |
| FR-5.2 | Each KR has: title, metric type (PERCENTAGE / NUMBER / BOOLEAN / CURRENCY), target value, current value, unit |
| FR-5.3 | KR progress auto-calculated as `(current / target) × 100` |
| FR-5.4 | Goal progress = weighted average of its KR progresses |

### FR-6 · Task Management
| ID | Requirement |
|----|-------------|
| FR-6.1 | Tasks can be created under a Key Result |
| FR-6.2 | Each task has: title, description, assignee, due date, status, priority |
| FR-6.3 | Task statuses: TODO → IN_PROGRESS → DONE / BLOCKED |
| FR-6.4 | Assignee can update task status and log completion notes |
| FR-6.5 | TEAM_HEAD can reassign tasks within the team |

### FR-7 · Progress Tracking
| ID | Requirement |
|----|-------------|
| FR-7.1 | Employees can submit progress check-ins (weekly) |
| FR-7.2 | Check-in captures: KR updates, blockers, notes |
| FR-7.3 | Managers can review and comment on check-ins |
| FR-7.4 | Historical progress stored as time-series snapshots |

### FR-8 · Productivity Score
| ID | Requirement |
|----|-------------|
| FR-8.1 | System calculates a transparent productivity score per employee per cycle |
| FR-8.2 | Score components and weights are visible to the employee |
| FR-8.3 | Department and team aggregate scores available to respective heads |
| FR-8.4 | Trend view over multiple cycles |

### FR-9 · Benchmarking
| ID | Requirement |
|----|-------------|
| FR-9.1 | Compare team averages within a department |
| FR-9.2 | Compare department averages within the organization |
| FR-9.3 | Identify top performers and teams needing support |
| FR-9.4 | Benchmarks use anonymized / aggregated data only |

### FR-10 · Employee Engagement
| ID | Requirement |
|----|-------------|
| FR-10.1 | ADMIN / DEPARTMENT_HEAD can create engagement surveys (pulse surveys) |
| FR-10.2 | Employees respond to Likert-scale and free-text questions |
| FR-10.3 | Responses are anonymous at the individual level |
| FR-10.4 | Engagement score computed per team / department |

### FR-11 · Notifications
| ID | Requirement |
|----|-------------|
| FR-11.1 | In-app notifications for: goal assignments, approaching deadlines, check-in reminders, survey invitations |
| FR-11.2 | Notification bell with unread count |
| FR-11.3 | Mark as read / mark all as read |

### FR-12 · Analytics Dashboards
| ID | Requirement |
|----|-------------|
| FR-12.1 | EMPLOYEE dashboard: own goals, KRs, tasks, productivity trend |
| FR-12.2 | TEAM_HEAD dashboard: team goals, member productivity, bottlenecks |
| FR-12.3 | DEPARTMENT_HEAD dashboard: department goals, team benchmarks, engagement |
| FR-12.4 | ADMIN dashboard: organization overview, department benchmarks, system health |

### FR-13 · e-Office Integration Layer
| ID | Requirement |
|----|-------------|
| FR-13.1 | Abstraction layer to ingest data from e-Office APIs (file movements, disposal times) |
| FR-13.2 | MVP: mock / simulated data; production: real API consumption |
| FR-13.3 | Mapping of e-Office file-disposal metrics to task completion metrics |

### FR-14 · Reports
| ID | Requirement |
|----|-------------|
| FR-14.1 | Generate PDF / CSV reports for: goal progress, productivity, engagement |
| FR-14.2 | Reports scoped by date range, department, team |
| FR-14.3 | Scheduled weekly summary reports (stretch goal) |

### FR-15 · Audit Logs
| ID | Requirement |
|----|-------------|
| FR-15.1 | Log every create / update / delete action with actor, timestamp, entity, old + new values |
| FR-15.2 | ADMIN can search and filter audit logs |
| FR-15.3 | Logs are immutable (append-only) |

---

## 2. Non-Functional Requirements

| ID | Category | Requirement |
|----|----------|-------------|
| NFR-1 | Performance | API response time ≤ 500 ms (p95) for CRUD operations |
| NFR-2 | Performance | Dashboard loads ≤ 2 s on broadband |
| NFR-3 | Security | All passwords hashed with BCrypt (cost ≥ 12) |
| NFR-4 | Security | JWT expiry: access 30 min, refresh 7 days |
| NFR-5 | Security | HTTPS enforced; CORS restricted to known origins |
| NFR-6 | Security | SQL injection & XSS prevention via parameterized queries and input sanitization |
| NFR-7 | Availability | Graceful error handling; no unhandled exceptions in production |
| NFR-8 | Scalability | Stateless backend; horizontal scaling via Docker containers |
| NFR-9 | Maintainability | Modular monolith architecture (clean separation of modules) |
| NFR-10 | Compliance | Data handling consistent with Indian Government IT guidelines |
| NFR-11 | Accessibility | WCAG 2.1 AA for core UI flows |
| NFR-12 | Localization | English primary; Hindi labels as stretch goal |
| NFR-13 | Documentation | Swagger UI auto-generated for all REST endpoints |
| NFR-14 | Testability | ≥ 70 % unit test coverage on backend service layer |
| NFR-15 | Deployment | Single `docker-compose up` to run the full stack locally |

---

## 3. User Stories

### 3.1 ADMIN Stories

| ID | Story |
|----|-------|
| US-A1 | As an ADMIN, I want to create departments so that the organization structure is set up. |
| US-A2 | As an ADMIN, I want to create teams within departments so that employees can be grouped. |
| US-A3 | As an ADMIN, I want to register new users and assign them roles so that they can access the system. |
| US-A4 | As an ADMIN, I want to activate / deactivate users so that I can manage access. |
| US-A5 | As an ADMIN, I want to create Organization Goals so that strategic direction is defined. |
| US-A6 | As an ADMIN, I want to view the full goal cascade tree so that I can see alignment across levels. |
| US-A7 | As an ADMIN, I want to view an organization-level dashboard with department benchmarks. |
| US-A8 | As an ADMIN, I want to search audit logs by actor, entity, or date range. |
| US-A9 | As an ADMIN, I want to create engagement surveys and distribute them. |
| US-A10 | As an ADMIN, I want to generate organization-wide productivity reports (PDF / CSV). |
| US-A11 | As an ADMIN, I want to configure productivity score weights so that the formula is transparent. |

### 3.2 DEPARTMENT_HEAD Stories

| ID | Story |
|----|-------|
| US-DH1 | As a DEPARTMENT_HEAD, I want to create Department Goals aligned to Organization Goals. |
| US-DH2 | As a DEPARTMENT_HEAD, I want to view all teams' goals and progress within my department. |
| US-DH3 | As a DEPARTMENT_HEAD, I want to see a department dashboard with team benchmarks and engagement scores. |
| US-DH4 | As a DEPARTMENT_HEAD, I want to create engagement surveys for my department. |
| US-DH5 | As a DEPARTMENT_HEAD, I want to identify bottlenecks by seeing overdue / blocked items. |
| US-DH6 | As a DEPARTMENT_HEAD, I want to generate department-level reports. |
| US-DH7 | As a DEPARTMENT_HEAD, I want to review employee check-ins submitted by team heads. |

### 3.3 TEAM_HEAD Stories

| ID | Story |
|----|-------|
| US-TH1 | As a TEAM_HEAD, I want to create Team Goals aligned to Department Goals. |
| US-TH2 | As a TEAM_HEAD, I want to assign tasks to team members. |
| US-TH3 | As a TEAM_HEAD, I want to reassign or reprioritize tasks within my team. |
| US-TH4 | As a TEAM_HEAD, I want to view my team's productivity scores and trends. |
| US-TH5 | As a TEAM_HEAD, I want to review weekly check-ins from my team members and add comments. |
| US-TH6 | As a TEAM_HEAD, I want to see a team dashboard highlighting blockers and workload distribution. |
| US-TH7 | As a TEAM_HEAD, I want to see engagement survey results for my team (aggregated). |

### 3.4 EMPLOYEE Stories

| ID | Story |
|----|-------|
| US-E1 | As an EMPLOYEE, I want to view my assigned goals and their Key Results. |
| US-E2 | As an EMPLOYEE, I want to create Individual Goals aligned to my Team Goal. |
| US-E3 | As an EMPLOYEE, I want to add Key Results to my goals with measurable targets. |
| US-E4 | As an EMPLOYEE, I want to update my task statuses and log completion notes. |
| US-E5 | As an EMPLOYEE, I want to submit weekly progress check-ins. |
| US-E6 | As an EMPLOYEE, I want to see my productivity score and understand its breakdown. |
| US-E7 | As an EMPLOYEE, I want to receive notifications for new assignments and deadlines. |
| US-E8 | As an EMPLOYEE, I want to respond to engagement surveys anonymously. |
| US-E9 | As an EMPLOYEE, I want to view my personal dashboard with goals, tasks, and trends. |

---

## 4. System Architecture

### 4.1 High-Level Architecture Diagram

```mermaid
graph TB
    subgraph Client["Frontend — React + TypeScript + Tailwind"]
        UI["SPA (Vite)"]
    end

    subgraph Server["Backend — Spring Boot"]
        API["REST Controllers"]
        SVC["Service Layer"]
        SEC["Spring Security + JWT Filter"]
        REPO["JPA Repositories"]
        SCHED["Scheduler (check-in reminders, score calc)"]
        INTEG["e-Office Integration Adapter"]
    end

    subgraph Data["Data Layer"]
        DB[("PostgreSQL")]
    end

    subgraph External["External Systems"]
        EOFFICE["e-Office APIs (future)"]
        MOCK["Mock e-Office Data (MVP)"]
    end

    UI -->|HTTPS / REST| SEC
    SEC --> API
    API --> SVC
    SVC --> REPO
    REPO --> DB
    SVC --> SCHED
    INTEG -->|REST| EOFFICE
    INTEG -->|File| MOCK
    SVC --> INTEG
```

### 4.2 Deployment Architecture

```mermaid
graph LR
    subgraph Docker Compose
        FE["frontend container<br/>(nginx + React build)"]
        BE["backend container<br/>(Spring Boot JAR)"]
        PG["postgres container"]
    end

    FE -->|proxy /api/*| BE
    BE --> PG
```

### 4.3 Architectural Decisions

| Decision | Choice | Rationale |
|----------|--------|-----------|
| Architecture style | Modular monolith | Simpler than microservices for a college project; modules are cleanly separated for future extraction |
| Frontend framework | React + Vite + TypeScript | Fast dev cycle, strong typing, large ecosystem |
| CSS | Tailwind CSS | User-requested; rapid prototyping |
| State management | React Context + React Query (TanStack Query) | Context for auth state; React Query for server-state caching |
| Backend framework | Spring Boot 3 | Mature, well-documented, strong security support |
| ORM | Spring Data JPA (Hibernate) | Reduces boilerplate, mature PostgreSQL support |
| Auth | JWT (access + refresh) | Stateless, scalable, works well with SPA |
| API style | REST + JSON | Simple, well-understood, matches Swagger tooling |
| Charts | Recharts | React-native, composable, lightweight |
| Reports | Apache POI (Excel) + iText (PDF) | Standard Java libraries for report generation |

---

## 5. Module Breakdown

```mermaid
graph TD
    subgraph Core
        AUTH["1. Auth Module"]
        USER["2. User Module"]
        ORG["3. Org Hierarchy Module"]
    end

    subgraph OKR
        GOAL["4. Goal/OKR Module"]
        KR["5. Key Results Module"]
        TASK["6. Task Module"]
        PROGRESS["7. Progress Module"]
    end

    subgraph Analytics
        PROD["8. Productivity Module"]
        BENCH["9. Benchmarking Module"]
        ENGAGE["10. Engagement Module"]
        DASH["12. Dashboard Module"]
        REPORT["14. Reports Module"]
    end

    subgraph Infrastructure
        NOTIF["11. Notification Module"]
        INTEG["13. e-Office Integration Module"]
        AUDIT["15. Audit Module"]
    end

    AUTH --> USER
    USER --> ORG
    ORG --> GOAL
    GOAL --> KR
    KR --> TASK
    TASK --> PROGRESS
    PROGRESS --> PROD
    PROD --> BENCH
    ENGAGE --> DASH
    PROD --> DASH
    BENCH --> DASH
    DASH --> REPORT
    INTEG --> TASK
```

| # | Module | Responsibility | Key Entities |
|---|--------|---------------|--------------|
| 1 | Auth | Login, JWT issue/refresh, password reset | — |
| 2 | User | CRUD users, roles, profile | User, Role |
| 3 | Org Hierarchy | Departments, teams, memberships | Department, Team, TeamMembership |
| 4 | Goal/OKR | CRUD goals at all levels, cascade links | Goal |
| 5 | Key Results | CRUD KRs under goals, progress calc | KeyResult |
| 6 | Task | CRUD tasks under KRs, assignment | Task |
| 7 | Progress | Weekly check-ins, progress snapshots | CheckIn, ProgressSnapshot |
| 8 | Productivity | Score calculation per cycle | ProductivityScore, ScoreConfig |
| 9 | Benchmarking | Aggregation and comparison | (uses ProductivityScore) |
| 10 | Engagement | Surveys, questions, responses, scoring | Survey, SurveyQuestion, SurveyResponse |
| 11 | Notification | In-app notifications | Notification |
| 12 | Dashboard | Aggregated views per role | (read-only views over other modules) |
| 13 | e-Office Integration | Adapter for external data | EOfficeFileRecord |
| 14 | Reports | PDF / CSV generation | (read-only + export) |
| 15 | Audit | Immutable action logs | AuditLog |

---

## 6. Database Entities & Relationships

### 6.1 Entity-Relationship Diagram

```mermaid
erDiagram
    USER ||--o{ TEAM_MEMBERSHIP : "belongs to"
    USER ||--o{ GOAL : "owns"
    USER ||--o{ TASK : "assigned to"
    USER ||--o{ CHECK_IN : "submits"
    USER ||--o{ NOTIFICATION : "receives"
    USER ||--o{ PRODUCTIVITY_SCORE : "has"
    USER ||--o{ SURVEY_RESPONSE : "responds"
    USER ||--o{ AUDIT_LOG : "performs"

    DEPARTMENT ||--o{ TEAM : "contains"
    TEAM ||--o{ TEAM_MEMBERSHIP : "has"

    GOAL ||--o{ GOAL : "parent-child cascade"
    GOAL ||--o{ KEY_RESULT : "defines"

    KEY_RESULT ||--o{ TASK : "breaks into"

    CHECK_IN ||--o{ CHECK_IN_ITEM : "includes"

    SURVEY ||--o{ SURVEY_QUESTION : "contains"
    SURVEY_QUESTION ||--o{ SURVEY_RESPONSE : "answered by"

    PRODUCTIVITY_SCORE }o--|| SCORE_CONFIG : "uses"
```

### 6.2 Entity Definitions

#### `users`
| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| email | VARCHAR(255) | UNIQUE, NOT NULL |
| password_hash | VARCHAR(255) | NOT NULL |
| first_name | VARCHAR(100) | NOT NULL |
| last_name | VARCHAR(100) | NOT NULL |
| role | ENUM | NOT NULL (ADMIN, DEPARTMENT_HEAD, TEAM_HEAD, EMPLOYEE) |
| designation | VARCHAR(150) | |
| is_active | BOOLEAN | DEFAULT true |
| created_at | TIMESTAMP | NOT NULL |
| updated_at | TIMESTAMP | NOT NULL |

#### `departments`
| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| name | VARCHAR(200) | UNIQUE, NOT NULL |
| code | VARCHAR(20) | UNIQUE, NOT NULL |
| description | TEXT | |
| head_id | UUID | FK → users.id |
| created_at | TIMESTAMP | NOT NULL |
| updated_at | TIMESTAMP | NOT NULL |

#### `teams`
| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| name | VARCHAR(200) | NOT NULL |
| department_id | UUID | FK → departments.id, NOT NULL |
| head_id | UUID | FK → users.id |
| created_at | TIMESTAMP | NOT NULL |
| updated_at | TIMESTAMP | NOT NULL |

> **Unique constraint:** (name, department_id)

#### `team_memberships`
| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| user_id | UUID | FK → users.id, NOT NULL |
| team_id | UUID | FK → teams.id, NOT NULL |
| joined_at | TIMESTAMP | NOT NULL |

> **Unique constraint:** (user_id, team_id)

#### `goals`
| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| title | VARCHAR(300) | NOT NULL |
| description | TEXT | |
| level | ENUM | NOT NULL (ORGANIZATION, DEPARTMENT, TEAM, INDIVIDUAL) |
| status | ENUM | NOT NULL (DRAFT, ACTIVE, COMPLETED, OVERDUE, CANCELLED) |
| priority | ENUM | NOT NULL (LOW, MEDIUM, HIGH, CRITICAL) |
| progress | DECIMAL(5,2) | DEFAULT 0.00 |
| start_date | DATE | NOT NULL |
| due_date | DATE | NOT NULL |
| parent_goal_id | UUID | FK → goals.id (nullable, self-ref) |
| owner_id | UUID | FK → users.id, NOT NULL |
| department_id | UUID | FK → departments.id (nullable) |
| team_id | UUID | FK → teams.id (nullable) |
| cycle | VARCHAR(20) | e.g. "Q3-2026" |
| created_at | TIMESTAMP | NOT NULL |
| updated_at | TIMESTAMP | NOT NULL |

#### `key_results`
| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| goal_id | UUID | FK → goals.id, NOT NULL |
| title | VARCHAR(300) | NOT NULL |
| metric_type | ENUM | NOT NULL (PERCENTAGE, NUMBER, BOOLEAN, CURRENCY) |
| target_value | DECIMAL(12,2) | NOT NULL |
| current_value | DECIMAL(12,2) | DEFAULT 0 |
| unit | VARCHAR(50) | e.g. "files", "₹", "%" |
| weight | DECIMAL(3,2) | DEFAULT 1.00 (for weighted avg) |
| progress | DECIMAL(5,2) | Computed |
| created_at | TIMESTAMP | NOT NULL |
| updated_at | TIMESTAMP | NOT NULL |

#### `tasks`
| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| key_result_id | UUID | FK → key_results.id, NOT NULL |
| title | VARCHAR(300) | NOT NULL |
| description | TEXT | |
| assignee_id | UUID | FK → users.id |
| status | ENUM | NOT NULL (TODO, IN_PROGRESS, DONE, BLOCKED) |
| priority | ENUM | NOT NULL (LOW, MEDIUM, HIGH, CRITICAL) |
| due_date | DATE | |
| completed_at | TIMESTAMP | |
| completion_note | TEXT | |
| created_at | TIMESTAMP | NOT NULL |
| updated_at | TIMESTAMP | NOT NULL |

#### `check_ins`
| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| user_id | UUID | FK → users.id, NOT NULL |
| cycle | VARCHAR(20) | NOT NULL |
| week_label | VARCHAR(20) | e.g. "W37-2026" |
| blockers | TEXT | |
| notes | TEXT | |
| submitted_at | TIMESTAMP | NOT NULL |
| reviewer_id | UUID | FK → users.id |
| reviewer_comment | TEXT | |
| reviewed_at | TIMESTAMP | |

#### `check_in_items`
| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| check_in_id | UUID | FK → check_ins.id, NOT NULL |
| key_result_id | UUID | FK → key_results.id, NOT NULL |
| previous_value | DECIMAL(12,2) | |
| updated_value | DECIMAL(12,2) | NOT NULL |
| comment | TEXT | |

#### `progress_snapshots`
| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| entity_type | ENUM | (GOAL, KEY_RESULT, TASK) |
| entity_id | UUID | NOT NULL |
| progress | DECIMAL(5,2) | NOT NULL |
| snapshot_date | DATE | NOT NULL |
| created_at | TIMESTAMP | NOT NULL |

#### `productivity_scores`
| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| user_id | UUID | FK → users.id, NOT NULL |
| cycle | VARCHAR(20) | NOT NULL |
| goal_completion_score | DECIMAL(5,2) | |
| task_completion_score | DECIMAL(5,2) | |
| timeliness_score | DECIMAL(5,2) | |
| checkin_consistency_score | DECIMAL(5,2) | |
| overall_score | DECIMAL(5,2) | NOT NULL |
| calculated_at | TIMESTAMP | NOT NULL |

> **Unique constraint:** (user_id, cycle)

#### `score_configs`
| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| component | VARCHAR(50) | UNIQUE, NOT NULL |
| weight | DECIMAL(3,2) | NOT NULL |
| description | TEXT | |
| updated_by | UUID | FK → users.id |
| updated_at | TIMESTAMP | NOT NULL |

#### `surveys`
| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| title | VARCHAR(300) | NOT NULL |
| description | TEXT | |
| created_by | UUID | FK → users.id, NOT NULL |
| target_scope | ENUM | (ORGANIZATION, DEPARTMENT, TEAM) |
| target_id | UUID | (nullable – dept or team id) |
| status | ENUM | (DRAFT, ACTIVE, CLOSED) |
| start_date | DATE | NOT NULL |
| end_date | DATE | NOT NULL |
| created_at | TIMESTAMP | NOT NULL |

#### `survey_questions`
| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| survey_id | UUID | FK → surveys.id, NOT NULL |
| question_text | TEXT | NOT NULL |
| question_type | ENUM | (LIKERT_5, FREE_TEXT) |
| order_index | INT | NOT NULL |

#### `survey_responses`
| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| question_id | UUID | FK → survey_questions.id, NOT NULL |
| respondent_id | UUID | FK → users.id, NOT NULL (stored for dedup; **never exposed in reports**) |
| likert_value | INT | (1–5, nullable) |
| text_value | TEXT | (nullable) |
| submitted_at | TIMESTAMP | NOT NULL |

> **Privacy:** `respondent_id` is used only to enforce one-response-per-user. All analytics queries aggregate and never return individual mappings.

#### `notifications`
| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| user_id | UUID | FK → users.id, NOT NULL |
| type | VARCHAR(50) | NOT NULL |
| title | VARCHAR(300) | NOT NULL |
| message | TEXT | |
| is_read | BOOLEAN | DEFAULT false |
| reference_type | VARCHAR(50) | e.g. "GOAL", "TASK", "SURVEY" |
| reference_id | UUID | |
| created_at | TIMESTAMP | NOT NULL |

#### `eoffice_file_records`
| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| file_number | VARCHAR(100) | NOT NULL |
| subject | TEXT | |
| assigned_to | UUID | FK → users.id |
| received_at | TIMESTAMP | |
| disposed_at | TIMESTAMP | |
| disposal_days | INT | Computed |
| source | ENUM | (MOCK, API) |
| synced_at | TIMESTAMP | NOT NULL |

#### `audit_logs`
| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| actor_id | UUID | FK → users.id, NOT NULL |
| action | VARCHAR(20) | (CREATE, UPDATE, DELETE) |
| entity_type | VARCHAR(50) | NOT NULL |
| entity_id | UUID | NOT NULL |
| old_value | JSONB | |
| new_value | JSONB | |
| ip_address | VARCHAR(45) | |
| timestamp | TIMESTAMP | NOT NULL |

---

## 7. REST API Design

### 7.1 Authentication

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| POST | `/api/auth/login` | Login, returns JWT pair | Public |
| POST | `/api/auth/refresh` | Refresh access token | Authenticated |
| POST | `/api/auth/logout` | Invalidate refresh token | Authenticated |
| POST | `/api/auth/forgot-password` | Send reset link | Public |
| POST | `/api/auth/reset-password` | Reset password with token | Public |

### 7.2 Users

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| GET | `/api/users` | List users (paginated, filterable) | ADMIN |
| POST | `/api/users` | Create user | ADMIN |
| GET | `/api/users/{id}` | Get user detail | ADMIN, Self |
| PUT | `/api/users/{id}` | Update user | ADMIN, Self (limited) |
| PATCH | `/api/users/{id}/status` | Activate / deactivate | ADMIN |
| GET | `/api/users/me` | Current user profile | Authenticated |

### 7.3 Departments

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| GET | `/api/departments` | List departments | Authenticated |
| POST | `/api/departments` | Create department | ADMIN |
| GET | `/api/departments/{id}` | Get department detail | Authenticated |
| PUT | `/api/departments/{id}` | Update department | ADMIN |
| DELETE | `/api/departments/{id}` | Delete department | ADMIN |

### 7.4 Teams

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| GET | `/api/departments/{deptId}/teams` | List teams in department | Authenticated |
| POST | `/api/departments/{deptId}/teams` | Create team | ADMIN, DEPARTMENT_HEAD |
| GET | `/api/teams/{id}` | Get team detail | Authenticated |
| PUT | `/api/teams/{id}` | Update team | ADMIN, DEPARTMENT_HEAD |
| DELETE | `/api/teams/{id}` | Delete team | ADMIN |
| POST | `/api/teams/{id}/members` | Add member | ADMIN, DEPARTMENT_HEAD, TEAM_HEAD |
| DELETE | `/api/teams/{id}/members/{userId}` | Remove member | ADMIN, DEPARTMENT_HEAD, TEAM_HEAD |

### 7.5 Goals

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| GET | `/api/goals` | List goals (filter by level, owner, status, cycle) | Scoped by role |
| POST | `/api/goals` | Create goal | Role-based (see matrix) |
| GET | `/api/goals/{id}` | Get goal with KRs | Scoped |
| PUT | `/api/goals/{id}` | Update goal | Owner, Manager |
| PATCH | `/api/goals/{id}/status` | Change status | Owner, Manager |
| GET | `/api/goals/{id}/cascade` | Get full cascade tree below this goal | Scoped |
| GET | `/api/goals/cascade/tree` | Full org cascade tree | ADMIN |

### 7.6 Key Results

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| GET | `/api/goals/{goalId}/key-results` | List KRs for a goal | Scoped |
| POST | `/api/goals/{goalId}/key-results` | Create KR | Goal owner |
| GET | `/api/key-results/{id}` | Get KR detail | Scoped |
| PUT | `/api/key-results/{id}` | Update KR | Goal owner |
| PATCH | `/api/key-results/{id}/progress` | Update current value | Goal owner |
| DELETE | `/api/key-results/{id}` | Delete KR | Goal owner |

### 7.7 Tasks

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| GET | `/api/key-results/{krId}/tasks` | List tasks for a KR | Scoped |
| POST | `/api/key-results/{krId}/tasks` | Create task | KR owner, TEAM_HEAD |
| GET | `/api/tasks/{id}` | Get task detail | Scoped |
| PUT | `/api/tasks/{id}` | Update task | Assignee, TEAM_HEAD |
| PATCH | `/api/tasks/{id}/status` | Change status | Assignee, TEAM_HEAD |
| GET | `/api/users/{userId}/tasks` | List tasks for a user | Self, Manager |

### 7.8 Check-Ins

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| POST | `/api/check-ins` | Submit check-in | EMPLOYEE |
| GET | `/api/check-ins` | List check-ins (filter by user, cycle, week) | Self, Manager |
| GET | `/api/check-ins/{id}` | Get check-in detail | Self, Manager |
| POST | `/api/check-ins/{id}/review` | Add reviewer comment | TEAM_HEAD, DEPARTMENT_HEAD |

### 7.9 Productivity

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| GET | `/api/productivity/me` | Own scores (all cycles) | Authenticated |
| GET | `/api/productivity/users/{userId}` | User's scores | Manager |
| GET | `/api/productivity/teams/{teamId}` | Team aggregate | TEAM_HEAD, DEPARTMENT_HEAD |
| GET | `/api/productivity/departments/{deptId}` | Dept aggregate | DEPARTMENT_HEAD, ADMIN |
| POST | `/api/productivity/calculate` | Trigger score calculation for a cycle | ADMIN |
| GET | `/api/productivity/config` | Get score weights | Authenticated |
| PUT | `/api/productivity/config` | Update score weights | ADMIN |

### 7.10 Benchmarking

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| GET | `/api/benchmarks/teams?departmentId=X&cycle=Y` | Compare teams in a dept | DEPARTMENT_HEAD, ADMIN |
| GET | `/api/benchmarks/departments?cycle=Y` | Compare departments | ADMIN |

### 7.11 Engagement

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| POST | `/api/surveys` | Create survey | ADMIN, DEPARTMENT_HEAD |
| GET | `/api/surveys` | List surveys | Scoped |
| GET | `/api/surveys/{id}` | Get survey with questions | Scoped |
| PUT | `/api/surveys/{id}` | Update survey | Creator |
| PATCH | `/api/surveys/{id}/status` | Activate / Close | Creator |
| POST | `/api/surveys/{id}/responses` | Submit responses | EMPLOYEE |
| GET | `/api/surveys/{id}/results` | Aggregated results | Creator, ADMIN |

### 7.12 Notifications

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| GET | `/api/notifications` | List own notifications | Authenticated |
| PATCH | `/api/notifications/{id}/read` | Mark as read | Authenticated |
| PATCH | `/api/notifications/read-all` | Mark all as read | Authenticated |
| GET | `/api/notifications/unread-count` | Unread count | Authenticated |

### 7.13 Reports

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| GET | `/api/reports/goals?format=pdf&...` | Goal progress report | Scoped by role |
| GET | `/api/reports/productivity?format=csv&...` | Productivity report | Scoped |
| GET | `/api/reports/engagement?surveyId=X&format=pdf` | Engagement report | Creator, ADMIN |

### 7.14 Dashboard

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| GET | `/api/dashboard/employee` | Employee dashboard data | EMPLOYEE |
| GET | `/api/dashboard/team-head` | Team head dashboard data | TEAM_HEAD |
| GET | `/api/dashboard/department-head` | Dept head dashboard data | DEPARTMENT_HEAD |
| GET | `/api/dashboard/admin` | Admin dashboard data | ADMIN |

### 7.15 e-Office Integration

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| POST | `/api/eoffice/sync` | Trigger manual sync | ADMIN |
| GET | `/api/eoffice/records` | List ingested records | ADMIN |

### 7.16 Audit Logs

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| GET | `/api/audit-logs` | Search / filter logs | ADMIN |

---

## 8. Role / Permission Matrix

| Resource | Action | ADMIN | DEPT_HEAD | TEAM_HEAD | EMPLOYEE |
|----------|--------|:-----:|:---------:|:---------:|:--------:|
| **Users** | Create / Deactivate | ✅ | ❌ | ❌ | ❌ |
| **Users** | View all | ✅ | Own dept | Own team | Self |
| **Users** | Edit profile | ✅ | Self | Self | Self |
| **Departments** | CRUD | ✅ | ❌ | ❌ | ❌ |
| **Teams** | Create / Delete | ✅ | Own dept | ❌ | ❌ |
| **Teams** | Add / Remove members | ✅ | Own dept | Own team | ❌ |
| **Org Goals** | CRUD | ✅ | ❌ | ❌ | ❌ |
| **Dept Goals** | CRUD | ✅ | Own dept | ❌ | ❌ |
| **Team Goals** | CRUD | ✅ | Own dept | Own team | ❌ |
| **Individual Goals** | CRUD | ✅ | Dept members | Team members | Self |
| **Key Results** | CRUD | ✅ | Dept goals | Team goals | Own goals |
| **Tasks** | Create / Assign | ✅ | Dept scope | Team scope | ❌ |
| **Tasks** | Update status | ✅ | Dept scope | Team scope | Assigned |
| **Check-ins** | Submit | ❌ | ❌ | ❌ | ✅ |
| **Check-ins** | Review | ✅ | Own dept | Own team | ❌ |
| **Productivity** | View own | ✅ | ✅ | ✅ | ✅ |
| **Productivity** | View team | ✅ | Own dept | Own team | ❌ |
| **Productivity** | View dept | ✅ | Own dept | ❌ | ❌ |
| **Productivity** | Configure weights | ✅ | ❌ | ❌ | ❌ |
| **Benchmarks** | View team compare | ✅ | Own dept | ❌ | ❌ |
| **Benchmarks** | View dept compare | ✅ | ❌ | ❌ | ❌ |
| **Surveys** | Create | ✅ | Own dept | ❌ | ❌ |
| **Surveys** | Respond | ❌ | ❌ | ❌ | ✅ |
| **Surveys** | View results | ✅ | Own dept | Own team (agg) | ❌ |
| **Reports** | Generate | ✅ | Own dept | Own team | Own |
| **Audit Logs** | View | ✅ | ❌ | ❌ | ❌ |
| **e-Office Sync** | Trigger | ✅ | ❌ | ❌ | ❌ |

---

## 9. Productivity Score Calculation

### 9.1 Design Philosophy

> The productivity score is **transparent** — every employee can see the formula, the weights, and their own component scores. It is **not** a surveillance metric; it measures goal progress and work habits.

### 9.2 Components

| Component | Default Weight | Calculation |
|-----------|:--------------:|-------------|
| **Goal Completion** | 0.35 | Average progress (%) across the employee's active goals in the cycle |
| **Task Completion** | 0.30 | `(tasks completed on time / total assigned tasks) × 100` |
| **Timeliness** | 0.20 | `100 − (avg days overdue across completed tasks × penalty_factor)` ; clamped to [0, 100] |
| **Check-in Consistency** | 0.15 | `(check-ins submitted / expected check-ins in cycle) × 100` |

### 9.3 Formula

```
Overall Score = Σ (component_score × component_weight)
```

Example (default weights):

```
Overall = (GoalCompletion × 0.35)
        + (TaskCompletion × 0.30)
        + (Timeliness     × 0.20)
        + (CheckInConsist × 0.15)
```

### 9.4 Ranges

| Score Range | Label | Color |
|-------------|-------|-------|
| 85 – 100 | Excellent | 🟢 Green |
| 70 – 84 | Good | 🔵 Blue |
| 50 – 69 | Needs Improvement | 🟡 Amber |
| 0 – 49 | At Risk | 🔴 Red |

### 9.5 Aggregation

- **Team Score** = average of all members' overall scores
- **Department Score** = average of all teams' scores
- **Organization Score** = average of all departments' scores

### 9.6 Configuration

Weights are stored in `score_configs` and editable by ADMIN. The system prevents weights from summing to anything other than 1.00.

---

## 10. Goal Cascade Design

### 10.1 Hierarchy

```
Organization Goal (created by ADMIN)
  └── Department Goal (created by DEPT_HEAD, linked to parent org goal)
        └── Team Goal (created by TEAM_HEAD, linked to parent dept goal)
              └── Individual Goal (created by EMPLOYEE, linked to parent team goal)
                    └── Key Results (measurable outcomes)
                          └── Tasks (actionable work items)
```

### 10.2 Rules

1. **Alignment is mandatory** — every goal (except Organization level) must reference a `parent_goal_id`.
2. **Level validation** — a Department Goal's parent must be an Organization Goal; a Team Goal's parent must be a Department Goal; etc.
3. **Progress rolls up** — an individual goal's progress is the weighted average of its KRs. A team goal's progress is the average of its child individual goals. This continues upward.
4. **Status propagation** — if all child goals are COMPLETED, the parent goal is auto-suggested for completion (but requires manual confirmation by the owner).

### 10.3 Cascade Visualization

The frontend renders a tree view using a recursive component:

```
📊 Org Goal: "Improve citizen service delivery" [75%]
  ├── 🏛️ Dept Goal: "Reduce file processing time" [80%]
  │     ├── 👥 Team Goal: "Digitize 500 pending files" [90%]
  │     │     ├── 👤 Individual: "Digitize 125 files (Q3)" [100%] ✅
  │     │     └── 👤 Individual: "Digitize 125 files (Q3)" [80%]
  │     └── 👥 Team Goal: "Implement e-Filing training" [70%]
  └── 🏛️ Dept Goal: "Increase e-Office adoption" [70%]
```

---

## 11. Engagement Score Design

### 11.1 Survey Structure

- A **Survey** contains multiple **Questions** (ordered).
- Question types: **LIKERT_5** (1=Strongly Disagree → 5=Strongly Agree) or **FREE_TEXT**.
- Surveys target a scope: ORGANIZATION, DEPARTMENT, or TEAM.

### 11.2 Score Calculation

For Likert questions:

```
Question Score = avg(all responses to this question)
Survey Score   = avg(all question scores)  → range [1.0, 5.0]
```

Normalized to 0–100 for dashboard display:

```
Engagement % = ((Survey Score − 1) / 4) × 100
```

### 11.3 Aggregation

| Scope | Calculation |
|-------|-------------|
| Team | Average of all team members' survey responses |
| Department | Average of all department teams' engagement scores |
| Organization | Average of all departments' engagement scores |

### 11.4 Privacy Guarantees

- Individual responses are **never** shown in reports.
- Minimum **5 responses** required before results are visible (to prevent de-anonymization).
- `respondent_id` is used solely for deduplication.

---

## 12. e-Office Integration Architecture

### 12.1 Design

```mermaid
graph LR
    subgraph MVP["MVP Phase"]
        MOCK_DATA["Mock JSON / CSV files"]
        ADAPTER["EOfficeAdapter (interface)"]
        MOCK_IMPL["MockEOfficeAdapter"]
    end

    subgraph Future["Production Phase"]
        EOFFICE_API["e-Office REST API"]
        API_IMPL["ApiEOfficeAdapter"]
    end

    MOCK_IMPL -->|implements| ADAPTER
    API_IMPL -->|implements| ADAPTER
    MOCK_IMPL --> MOCK_DATA
    API_IMPL --> EOFFICE_API
    ADAPTER --> SVC["EOfficeService"]
    SVC --> DB["eoffice_file_records table"]
```

### 12.2 Adapter Interface

```java
public interface EOfficeAdapter {
    List<EOfficeFileDTO> fetchFileRecords(LocalDate from, LocalDate to);
    Optional<EOfficeFileDTO> fetchFileByNumber(String fileNumber);
}
```

### 12.3 Metric Mapping

| e-Office Metric | Platform Metric |
|------------------|----------------|
| Files received | Tasks assigned |
| Files disposed | Tasks completed |
| Disposal time (days) | Task completion time |
| Pending files > 30 days | Overdue tasks |

---

## 13. Recommended Folder Structure

### 13.1 Backend — Spring Boot

```
backend/
├── src/main/java/com/athena/eoffice/
│   ├── EOfficeApplication.java
│   ├── config/
│   │   ├── SecurityConfig.java
│   │   ├── JwtConfig.java
│   │   ├── CorsConfig.java
│   │   ├── SwaggerConfig.java
│   │   └── AuditConfig.java
│   ├── auth/
│   │   ├── controller/AuthController.java
│   │   ├── dto/LoginRequest.java
│   │   ├── dto/LoginResponse.java
│   │   ├── dto/RefreshRequest.java
│   │   ├── service/AuthService.java
│   │   └── security/
│   │       ├── JwtTokenProvider.java
│   │       ├── JwtAuthenticationFilter.java
│   │       └── UserDetailsServiceImpl.java
│   ├── user/
│   │   ├── controller/UserController.java
│   │   ├── dto/UserDTO.java
│   │   ├── dto/CreateUserRequest.java
│   │   ├── entity/User.java
│   │   ├── entity/Role.java
│   │   ├── repository/UserRepository.java
│   │   └── service/UserService.java
│   ├── organization/
│   │   ├── controller/DepartmentController.java
│   │   ├── controller/TeamController.java
│   │   ├── dto/...
│   │   ├── entity/Department.java
│   │   ├── entity/Team.java
│   │   ├── entity/TeamMembership.java
│   │   ├── repository/...
│   │   └── service/...
│   ├── goal/
│   │   ├── controller/GoalController.java
│   │   ├── dto/...
│   │   ├── entity/Goal.java
│   │   ├── entity/GoalLevel.java
│   │   ├── entity/GoalStatus.java
│   │   ├── repository/GoalRepository.java
│   │   └── service/GoalService.java
│   ├── keyresult/
│   │   ├── controller/KeyResultController.java
│   │   ├── dto/...
│   │   ├── entity/KeyResult.java
│   │   ├── entity/MetricType.java
│   │   ├── repository/KeyResultRepository.java
│   │   └── service/KeyResultService.java
│   ├── task/
│   │   ├── controller/TaskController.java
│   │   ├── dto/...
│   │   ├── entity/Task.java
│   │   ├── entity/TaskStatus.java
│   │   ├── repository/TaskRepository.java
│   │   └── service/TaskService.java
│   ├── progress/
│   │   ├── controller/CheckInController.java
│   │   ├── dto/...
│   │   ├── entity/CheckIn.java
│   │   ├── entity/CheckInItem.java
│   │   ├── entity/ProgressSnapshot.java
│   │   ├── repository/...
│   │   └── service/...
│   ├── productivity/
│   │   ├── controller/ProductivityController.java
│   │   ├── dto/...
│   │   ├── entity/ProductivityScore.java
│   │   ├── entity/ScoreConfig.java
│   │   ├── repository/...
│   │   └── service/ProductivityService.java
│   ├── benchmark/
│   │   ├── controller/BenchmarkController.java
│   │   ├── dto/...
│   │   └── service/BenchmarkService.java
│   ├── engagement/
│   │   ├── controller/SurveyController.java
│   │   ├── dto/...
│   │   ├── entity/Survey.java
│   │   ├── entity/SurveyQuestion.java
│   │   ├── entity/SurveyResponse.java
│   │   ├── repository/...
│   │   └── service/...
│   ├── notification/
│   │   ├── controller/NotificationController.java
│   │   ├── dto/...
│   │   ├── entity/Notification.java
│   │   ├── repository/NotificationRepository.java
│   │   └── service/NotificationService.java
│   ├── dashboard/
│   │   ├── controller/DashboardController.java
│   │   ├── dto/...
│   │   └── service/DashboardService.java
│   ├── report/
│   │   ├── controller/ReportController.java
│   │   └── service/ReportService.java
│   ├── eoffice/
│   │   ├── controller/EOfficeController.java
│   │   ├── adapter/EOfficeAdapter.java
│   │   ├── adapter/MockEOfficeAdapter.java
│   │   ├── dto/EOfficeFileDTO.java
│   │   ├── entity/EOfficeFileRecord.java
│   │   ├── repository/...
│   │   └── service/EOfficeService.java
│   ├── audit/
│   │   ├── controller/AuditLogController.java
│   │   ├── entity/AuditLog.java
│   │   ├── listener/AuditEventListener.java
│   │   ├── repository/AuditLogRepository.java
│   │   └── service/AuditLogService.java
│   └── common/
│       ├── dto/PageResponse.java
│       ├── dto/ErrorResponse.java
│       ├── exception/GlobalExceptionHandler.java
│       ├── exception/ResourceNotFoundException.java
│       ├── exception/UnauthorizedException.java
│       └── util/DateUtils.java
├── src/main/resources/
│   ├── application.yml
│   ├── application-dev.yml
│   ├── application-prod.yml
│   ├── db/migration/          # Flyway migration scripts
│   │   ├── V1__init_schema.sql
│   │   └── V2__seed_data.sql
│   └── mock/
│       └── eoffice_sample.json
├── src/test/java/com/athena/eoffice/
│   ├── auth/service/AuthServiceTest.java
│   ├── goal/service/GoalServiceTest.java
│   ├── productivity/service/ProductivityServiceTest.java
│   └── ...
├── pom.xml
└── Dockerfile
```

### 13.2 Frontend — React + TypeScript + Tailwind

```
frontend/
├── public/
│   └── favicon.ico
├── src/
│   ├── main.tsx
│   ├── App.tsx
│   ├── api/
│   │   ├── axiosInstance.ts          # Axios with interceptors
│   │   ├── authApi.ts
│   │   ├── userApi.ts
│   │   ├── departmentApi.ts
│   │   ├── teamApi.ts
│   │   ├── goalApi.ts
│   │   ├── keyResultApi.ts
│   │   ├── taskApi.ts
│   │   ├── checkInApi.ts
│   │   ├── productivityApi.ts
│   │   ├── benchmarkApi.ts
│   │   ├── surveyApi.ts
│   │   ├── notificationApi.ts
│   │   ├── dashboardApi.ts
│   │   └── reportApi.ts
│   ├── auth/
│   │   ├── AuthContext.tsx
│   │   ├── ProtectedRoute.tsx
│   │   └── useAuth.ts
│   ├── components/
│   │   ├── layout/
│   │   │   ├── Sidebar.tsx
│   │   │   ├── TopNav.tsx
│   │   │   ├── MainLayout.tsx
│   │   │   └── BreadcrumbNav.tsx
│   │   ├── common/
│   │   │   ├── Button.tsx
│   │   │   ├── Modal.tsx
│   │   │   ├── DataTable.tsx
│   │   │   ├── StatusBadge.tsx
│   │   │   ├── ProgressBar.tsx
│   │   │   ├── ScoreCard.tsx
│   │   │   ├── EmptyState.tsx
│   │   │   └── LoadingSpinner.tsx
│   │   ├── charts/
│   │   │   ├── ProductivityTrendChart.tsx
│   │   │   ├── GoalProgressChart.tsx
│   │   │   ├── BenchmarkBarChart.tsx
│   │   │   ├── EngagementRadarChart.tsx
│   │   │   └── TaskStatusPieChart.tsx
│   │   └── goal/
│   │       ├── GoalCard.tsx
│   │       ├── GoalCascadeTree.tsx
│   │       └── KeyResultProgress.tsx
│   ├── pages/
│   │   ├── auth/
│   │   │   ├── LoginPage.tsx
│   │   │   └── ForgotPasswordPage.tsx
│   │   ├── dashboard/
│   │   │   ├── EmployeeDashboard.tsx
│   │   │   ├── TeamHeadDashboard.tsx
│   │   │   ├── DeptHeadDashboard.tsx
│   │   │   └── AdminDashboard.tsx
│   │   ├── users/
│   │   │   ├── UserListPage.tsx
│   │   │   └── UserProfilePage.tsx
│   │   ├── organization/
│   │   │   ├── DepartmentListPage.tsx
│   │   │   ├── TeamListPage.tsx
│   │   │   └── OrgTreePage.tsx
│   │   ├── goals/
│   │   │   ├── GoalListPage.tsx
│   │   │   ├── GoalDetailPage.tsx
│   │   │   ├── GoalCascadePage.tsx
│   │   │   └── CreateGoalPage.tsx
│   │   ├── tasks/
│   │   │   ├── TaskListPage.tsx
│   │   │   └── TaskDetailPage.tsx
│   │   ├── checkins/
│   │   │   ├── CheckInFormPage.tsx
│   │   │   └── CheckInHistoryPage.tsx
│   │   ├── productivity/
│   │   │   ├── MyProductivityPage.tsx
│   │   │   ├── TeamProductivityPage.tsx
│   │   │   └── ScoreConfigPage.tsx
│   │   ├── benchmarks/
│   │   │   └── BenchmarkPage.tsx
│   │   ├── engagement/
│   │   │   ├── SurveyListPage.tsx
│   │   │   ├── SurveyFormPage.tsx
│   │   │   ├── SurveyRespondPage.tsx
│   │   │   └── SurveyResultsPage.tsx
│   │   ├── reports/
│   │   │   └── ReportsPage.tsx
│   │   ├── notifications/
│   │   │   └── NotificationsPage.tsx
│   │   └── audit/
│   │       └── AuditLogPage.tsx
│   ├── hooks/
│   │   ├── useGoals.ts
│   │   ├── useProductivity.ts
│   │   ├── useNotifications.ts
│   │   └── usePagination.ts
│   ├── types/
│   │   ├── user.ts
│   │   ├── goal.ts
│   │   ├── keyResult.ts
│   │   ├── task.ts
│   │   ├── checkIn.ts
│   │   ├── productivity.ts
│   │   ├── survey.ts
│   │   ├── notification.ts
│   │   └── common.ts
│   ├── utils/
│   │   ├── dateUtils.ts
│   │   ├── scoreUtils.ts
│   │   └── formatters.ts
│   └── styles/
│       └── index.css              # Tailwind directives + custom tokens
├── index.html
├── tailwind.config.ts
├── tsconfig.json
├── vite.config.ts
├── package.json
└── Dockerfile
```

### 13.3 Root

```
Athena/
├── backend/                    # Spring Boot app
├── frontend/                   # React app
├── docker-compose.yml          # Full stack orchestration
├── .env.example                # Environment template
├── docs/
│   ├── system-design.md        # This document
│   ├── api-collection.json     # Postman / Insomnia collection
│   └── erd.png                 # Database diagram export
└── README.md
```

---

## 14. Open Questions

> [!IMPORTANT]
> Please review and respond to these before implementation begins.

1. **Cycle definition** — Should productivity scores be calculated quarterly (Q1–Q4) or should the cycle period be configurable (monthly, quarterly, half-yearly)?

2. **Tailwind version** — You requested Tailwind CSS. Shall I use **Tailwind v3** (stable, CDN-friendly) or **Tailwind v4** (latest, CSS-first config)?

3. **e-Office mock data** — I plan to ship sample JSON files simulating e-Office file records. Should these be realistic (using NIC e-Office field names like `fileNumber`, `receiptDate`, `currentMarkTo`) or simplified?

4. **Report generation** — For the MVP, is PDF generation (using iText / OpenPDF on the backend) required, or is CSV-only acceptable to reduce scope?

5. **Email delivery** — Password reset requires email. Should I integrate a real SMTP provider (e.g. Gmail SMTP for testing) or just log the reset link to the console for the MVP?

---

## 15. Verification Plan

### Automated Tests
- `mvn test` — backend unit tests (service layer, productivity calculation, goal cascade validation)
- `npm test` — frontend component tests (key flows)
- API integration tests via Swagger UI / Postman collection

### Manual Verification
- `docker-compose up` — full stack boots with seeded data
- Walk through each role's dashboard
- Create a goal cascade from Org → Individual → KR → Task
- Submit a check-in and verify productivity score updates
- Create and respond to a survey; verify engagement score
- Generate a report

---

## Proposed Changes

This is a greenfield project. The implementation will create the following components in order:

### Phase 1 — Foundation
#### [NEW] `docker-compose.yml` — Docker orchestration
#### [NEW] `backend/` — Spring Boot project (Maven, Java 17+)
#### [NEW] `frontend/` — Vite + React + TypeScript + Tailwind project
#### [NEW] Database schema — Flyway migrations

### Phase 2 — Core Modules
#### [NEW] Auth module (login, JWT, security config)
#### [NEW] User module (CRUD, roles)
#### [NEW] Organization module (departments, teams, memberships)

### Phase 3 — OKR Engine
#### [NEW] Goal module (CRUD, cascade, progress rollup)
#### [NEW] Key Result module (CRUD, progress calculation)
#### [NEW] Task module (CRUD, status management)

### Phase 4 — Tracking & Scoring
#### [NEW] Progress module (check-ins, snapshots)
#### [NEW] Productivity module (score calculation, config)
#### [NEW] Benchmarking module (aggregation, comparison)

### Phase 5 — Engagement & Analytics
#### [NEW] Engagement module (surveys, scoring)
#### [NEW] Notification module
#### [NEW] Dashboard module (role-based views)
#### [NEW] Reports module (PDF / CSV export)

### Phase 6 — Integration & Audit
#### [NEW] e-Office integration module (adapter pattern, mock data)
#### [NEW] Audit module (event listener, immutable logs)

### Phase 7 — Polish
#### Frontend pages for all modules
#### Recharts dashboards
#### Swagger API docs
#### Seed data for demo
