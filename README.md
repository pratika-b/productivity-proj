# Athena — e-Office Productivity & Employee Engagement Platform

> **Phase 1 complete** — Project foundation scaffolded.  
> See [CONTEXT.md](./CONTEXT.md) for the full project state and phase tracker.

---

## 📋 Overview

Athena is a **modular monolith** web application for government e-Office productivity management. It provides:

- **Goal / OKR management** cascaded from Organization → Department → Team → Individual
- **Productivity scoring** with transparent, explainable scores per employee
- **Employee engagement** through pulse surveys
- **e-Office integration** via an adapter pattern (mock → real API)

---

## 🏗️ Tech Stack

| Layer    | Technology |
|----------|-----------|
| Frontend | React 19 + TypeScript + Vite + Tailwind CSS v3 |
| Backend  | Java 17 + Spring Boot 3.3 + Spring Data JPA |
| Database | PostgreSQL 16 |
| Auth     | Spring Security + JWT *(Phase 2)* |
| Docs     | Springdoc OpenAPI 3 / Swagger UI |
| Deploy   | Docker + Docker Compose |

---

## 🚀 Quick Start

### Prerequisites

| Tool        | Version  |
|-------------|---------|
| Java        | 17      |
| Maven       | 3.9+    |
| Node.js     | 22+     |
| npm         | 10+     |
| PostgreSQL  | 16      |
| Docker      | 24+     |

### 1. Clone & configure

```bash
git clone <repo-url> && cd Athena
cp .env.example .env
# Edit .env — set DB_PASSWORD and other values
```

### 2. Start with Docker Compose (recommended)

```bash
# Start only the database (for local Spring Boot / Vite dev):
docker compose up db -d

# Or start everything:
docker compose up -d
```

### 3. Run the backend

```bash
cd backend
JAVA_HOME=$(/usr/libexec/java_home -v 17) \
  SPRING_PROFILES_ACTIVE=dev \
  mvn spring-boot:run
```

The API starts at **http://localhost:8080/api**  
Swagger UI: **http://localhost:8080/api/swagger-ui.html**

### 4. Run the frontend

```bash
cd frontend
npm install
npm run dev
```

The app opens at **http://localhost:5173**

---

## 📁 Project Structure

```
Athena/
├── backend/                        ← Spring Boot 3.3 API
│   ├── src/main/java/com/athena/eoffice/
│   │   ├── AthenaApplication.java  ← Entry point
│   │   ├── common/
│   │   │   ├── config/             ← CORS, OpenAPI config
│   │   │   ├── exception/          ← GlobalExceptionHandler + exception types
│   │   │   └── response/           ← ApiResponse<T>, ApiError envelopes
│   │   └── health/                 ← GET /api/health/ping
│   └── src/main/resources/
│       └── application.yml         ← Multi-profile config (dev/prod)
│
├── frontend/                       ← React + TypeScript + Vite
│   ├── src/
│   │   ├── api/axiosInstance.ts    ← Axios client
│   │   ├── components/
│   │   │   ├── layout/AppLayout.tsx ← Sidebar + TopBar shell
│   │   │   └── ui/                 ← Button, Card, Input, Modal, Table, Loading
│   │   ├── pages/                  ← Route-level page components
│   │   └── App.tsx                 ← Router + QueryClient setup
│   ├── tailwind.config.js          ← Custom design tokens
│   ├── Dockerfile                  ← Multi-stage Nginx build
│   └── nginx.conf                  ← SPA routing + /api proxy
│
├── docs/
│   └── system-design.md            ← Full system design (canonical)
│
├── docker-compose.yml              ← Full-stack local orchestration
├── .env.example                    ← Environment variable template
├── .gitignore
├── CONTEXT.md                      ← Project state & phase tracker
└── README.md                       ← This file
```

---

## 🔗 API Endpoints (Phase 1)

| Method | Path                    | Description            |
|--------|------------------------|------------------------|
| `GET`  | `/api/health/ping`     | Liveness check         |
| `GET`  | `/api/actuator/health` | Spring Actuator health |
| `GET`  | `/api/swagger-ui.html` | Swagger UI             |
| `GET`  | `/api/v3/api-docs`     | OpenAPI JSON spec      |

---

## 🚦 Phase Tracker

| Phase | Description | Status |
|-------|-------------|--------|
| Phase 0 | System design & planning | ✅ Complete |
| **Phase 1** | **Foundation (this phase)** | ✅ **Complete** |
| Phase 2 | Auth, User, Organization | ⬜ Not started |
| Phase 3 | OKR Engine — Goals, KRs, Tasks | ⬜ Not started |
| Phase 4 | Tracking & Scoring | ⬜ Not started |
| Phase 5 | Engagement & Analytics | ⬜ Not started |
| Phase 6 | Integration & Audit | ⬜ Not started |
| Phase 7 | Polish & Demo | ⬜ Not started |

---

## 🧪 Verification

```bash
# Backend health check
curl http://localhost:8080/api/health/ping

# Expected response:
# { "success": true, "message": "pong", "data": { "status": "UP", ... } }
```

---

## 📝 Contributing

1. Branch from `main`
2. Follow the package structure in `CONTEXT.md`
3. All API responses must use `ApiResponse<T>` / `ApiError` envelopes
4. All secrets in `.env` — never hard-code credentials
