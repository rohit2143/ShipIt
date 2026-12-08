# ShipIt — Autonomous Containerized PaaS Platform

ShipIt is a self-hostable Platform-as-a-Service (PaaS) built with **Java 21 / Spring Boot**, **PostgreSQL**, **Docker**, and **React / Vite / Tailwind CSS**. It connects to GitHub repositories, detects application stacks automatically, builds containerized images, allocates isolated ports and runtime limits, streams live SSE build logs, monitors container health, diagnoses failed deployments, supports instant image-reused rollbacks, and exposes managed reverse-proxy URLs.

---

## Architecture Overview

```mermaid
flowchart LR
    U[Developer Browser] --> FE[React + Vite UI / Nginx]
    GH[GitHub App & Webhooks] --> BE[Spring Boot API Server]
    FE --> BE
    BE --> PG[(PostgreSQL)]
    BE --> Q[PostgreSQL Job Queue SKIP LOCKED]
    Q --> W[Background Worker]
    W --> CL[Git Clone + Stack Detector]
    CL --> DB[Docker Build Engine]
    DB --> CR[Container Runtime 10000-20000]
    CR --> HM[Health Monitor + Stats]
    BE --> DD[Deployment Doctor Analyzer]
    BE --> RP[Reverse Proxy + Nginx Generator]
    RP --> CR
```

---

## Implemented Modules

| Module | Capability | Key Components |
| --- | --- | --- |
| **1. Auth & Users** | Email/password JWT + refresh tokens, GitHub & Google OAuth | `AuthController`, `OAuthController`, `JwtService`, `SecurityConfig` |
| **2. GitHub Integration** | GitHub App repository sync, scoped installation tokens, HMAC-SHA256 push webhooks | `GitHubAppController`, `GitHubWebhookController`, `GitHubWebhookService` |
| **3. Projects & Secrets** | Project config (`branch`, `rootDirectory`, `port`, `autoDeploy`) + AES-encrypted env vars | `ProjectController`, `ProjectEnvironmentVariableController`, `EncryptionService` |
| **4. Deployments** | Manual/webhook/retry triggers, state machine (`QUEUED` -> `SUCCESS`/`FAILED`), cancellation | `DeploymentController`, `DeploymentService` |
| **5. Job Queue & Worker** | Atomic `FOR UPDATE SKIP LOCKED` job claiming, heartbeats, stale job recovery | `DeploymentJobRepository`, `DeploymentWorker`, `DefaultDeploymentTaskHandler` |
| **6. Build Engine** | Auto-detects custom `Dockerfile`, Maven Spring Boot, Node/MERN/Vite, multi-stage Docker builds | `ProjectDetector`, `DockerfileGenerator`, `DockerBuildService` |
| **7. Container Engine** | Dynamic host port allocation (`10000-20000`), `512m` memory / CPU caps, HTTP readiness probes | `DockerContainerService`, `PortAllocator`, `ContainerHealthChecker` |
| **8. Live Logs & Redaction** | DB-persisted sequence logs, secret scrubbing, live SSE streaming & plain-text download | `DeploymentLogController`, `DeploymentLogService`, `DeploymentLogBroadcaster`, `LogRedactor` |
| **9. Health & Monitoring** | Scheduled readiness probes, `docker stats` CPU/RAM/PID telemetry, deployment history | `MonitoringController`, `DeploymentHealthMonitor`, `DockerStatsCollector` |
| **10. Rollback & Recovery** | Safe image-reused rollbacks from preserved `SUCCESS` deployments + audit log | `RollbackController`, `RollbackService`, `RollbackRecord` |
| **11. Deployment Doctor** | Deterministic rule-based failure diagnosis separating verbatim log evidence, likely causes, and fixes | `DeploymentDoctorController`, `DeploymentDoctorService`, `RuleBasedLogAnalyzer` |
| **12. Reverse Proxy & URLs** | Unique app slugs, `.shipit.local` / custom domain Nginx config generator, local `/apps/{slug}/` gateway | `AppRouteController`, `LocalGatewayProxyController`, `ReverseProxyService`, `NginxConfigGenerator` |
| **13. Dashboard UI** | Responsive React + TypeScript developer console across Overview, Deployments, Containers, Env Vars, Settings | `frontend/src/pages/*` |

---

## Core API Endpoints

- **Auth:** `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `POST /api/v1/auth/refresh`, `GET /api/v1/auth/me`
- **GitHub & Projects:** `GET /api/v1/github/repositories`, `POST /api/v1/github/webhooks`, `GET/POST/PATCH/DELETE /api/v1/projects/**`
- **Environment Variables:** `GET/PUT/DELETE /api/v1/projects/{id}/env-vars/**`
- **Deployments & Logs:** `POST /api/v1/projects/{id}/deployments`, `POST /api/v1/deployments/{id}/cancel`, `POST /api/v1/deployments/{id}/retry`, `GET /api/v1/deployments/{id}/logs/stream`, `GET /api/v1/deployments/{id}/logs/history`, `GET /api/v1/deployments/{id}/logs/download`
- **Containers, Health & Rollback:** `GET/POST /api/v1/deployments/{id}/container/**`, `GET /api/v1/projects/{id}/health`, `GET /api/v1/projects/{id}/rollbacks/candidates`, `POST /api/v1/deployments/{id}/rollback`
- **Deployment Doctor & Reverse Proxy:** `GET /api/v1/deployments/{id}/diagnosis`, `GET/PATCH /api/v1/projects/{id}/route`, `POST /api/v1/projects/{id}/route/sync`, `GET /api/v1/projects/{id}/route/nginx-config`, `ANY /apps/{appIdentifier}/**`

---

## Local Development Setup

### Prerequisites
- Java 21, Maven (`./mvnw`), Node.js 20+, Docker Engine, PostgreSQL 17

### 1. Start PostgreSQL & Configure Environment
Ensure PostgreSQL is running (e.g., `shipit-postgres` on port `5432`) and create `backend/.env` and `frontend/.env` from `frontend/.env.example`. Place your GitHub App `.pem` file under `secrets/github-app-private-key.pem`.

### 2. Run the Backend
```bash
cd backend
./mvnw spring-boot:run
```

### 3. Run the Frontend
```bash
cd frontend
npm install
npm run dev
```
Open `http://localhost:5173`.

### 4. Run Tests & Production Builds
```bash
# Backend unit & Spring Boot integration tests
cd backend && ./mvnw test

# Frontend TypeScript check & Vite bundle
cd frontend && npm run build
```

For production VPS deployment using Docker Compose and Nginx/TLS, see [DEPLOYMENT.md](./DEPLOYMENT.md).
