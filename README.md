# SilentCore

> **The API & website monitor that catches `200 OK` lies and keeps free-tier deployments warm.**

[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
[![Tech Stack](https://img.shields.io/badge/Java-21%20LTS-blue) ![Spring%20Boot](https://img.shields.io/badge/Spring%20Boot-4.2.0-green) ![React%2019](https://img.shields.io/badge/React-19.3-informational) ![TypeScript](https://img.shields.io/badge/TypeScript-7.0-blue)](https://github.com/sumeetkl11/pulseguard)

SilentCore is a full-stack API uptime, deterministic **Silent Failure / Schema Drift Detection**, and **10-Minute Keep-Alive** monitoring platform built with **Java 21 + Spring Boot 4.2** and **React 19 + TypeScript 7**.

---

## The Problem

Traditional uptime monitors only check whether an endpoint returns `200 OK`. When a third-party or production API silently drops a required JSON field, flips a data type, or serves an HTML error page with status `200`, downstream apps break while traditional monitors stay green.

SilentCore infers a **value-free structural JSON schema baseline** automatically (zero PII stored), flags breaking drift immediately, deduplicates alerts, and optionally explains the exact diff using Google Gemini grounded on your own past-incident history.

**Why it matters:** Your frontend may return `200 OK` with HTML, while your backend `/health` JSON API returns `500` — SilentCore catches both.

```diff
HTTP 200 OK (Traditional monitor: GREEN)
- $.data.tracking_id : string   (Baseline v1, locked after 5 healthy probes)
+ $.data.tracking_id : missing  (BREAKING drift -> Incident opened + Resend/Webhook alert)
- $.data.price       : number
+ $.data.price       : string   (BREAKING type flip)
```

---

## How It Works

```mermaid
flowchart TD
    UI["React 19 + Vite 8 + Tailwind 4 + TanStack Query + Zustand"] --> API["Spring Boot 4.2 (Java 21 Virtual Threads)"]
    API --> PG[("Neon PostgreSQL + pgvector")]
    API --> Redis[("Upstash Redis (TLS rediss://)")]
    API --> Kafka["Aiven Apache Kafka (SASL_SSL)"]
    Kafka --> Consumers["State Machine · Drift Classifier · Rollups · Alerts · Optional Gemini AI"]
    Consumers --> Resend["Resend Email / Webhooks"]
    Consumers --> Gemini["Google Gemini API"]
    API -->|OTLP Push| Grafana["Grafana Cloud Free"]
```

**Backend + Cloud Split:** Local machine (`D:\codes\PulseGuard`) runs Spring Boot backend (`:8080`) and Vite frontend (`:5173`). Stateful data planes remain on managed free tiers: Neon PostgreSQL + `pgvector`, Upstash Redis (`rediss://`), Aiven Kafka (`SASL_SSL`).

---

## Key Capabilities

**1. Deterministic Schema Drift & Anti-Flapping** — Value-free JSON AST learned over `5` consecutive `2xx` checks (`INFO` / `WARNING` / `BREAKING`), 1-click **Accept New Baseline**, 4-state lifecycle (`UP -> DEGRADED -> CONFIRMED_DOWN -> RECOVERED`), TLS expiry countdown.

**2. Keep-Alive & Paired Full-Stack Monitoring** — `KEEP_ALIVE_10M` (`600s`) preset, batch multi-endpoint stack creation (`POST /api/v1/monitors/batch`), Monitor Groups rollups, and Public Status Pages (`/status/:slug`).

**3. Interactive Chaos Studio & Grounded AI** — Per-user isolated Chaos Simulator (`/api/v1/chaos/target/{userId}`) with 3-step guided walkthrough; optional Google Gemini Drift Explainer & Tenant-Isolated AI Assistant with **Hybrid BYOK** (AES-256-GCM encrypted user key) and `pgvector` (`768d`) past-incident memory. Core monitoring runs 100% deterministically without an AI key.

**4. Security, Auth & Team Workspaces** — DNS-resolved SSRF Guard (blocks loopback/RFC1918/`169.254.169.254`, disables redirects, `1 MB` cap), `HttpOnly; SameSite=Lax` rotating refresh cookies + `Origin` CSRF guard, `BCrypt(12)`, auth brute-force rate limiting, Google OAuth2, Active Sessions management, and RBAC Team Workspaces (`OWNER / EDITOR / VIEWER`) with activity feed.

---

## Live Demo

- **Web App:** `https://silentcore-ops.vercel.app`
- **API Health:** `https://pulseguard-api-5bv1.onrender.com/actuator/health/liveness`

**4-step Chaos Demo** (try without touching code):

1. Sign in (Email/Password or Google) and open **Chaos Simulator** (`/chaos`).
2. Click **Create Chaos Monitor** and run `5` probes under `HEALTHY_JSON` to lock Baseline `v1`.
3. Switch fault mode to `SCHEMA_BREAK_MISSING_FIELD` or `SCHEMA_BREAK_TYPE_FLIP` and run a check.
4. Inspect the `SCHEMA_DRIFT` incident diff and click **Accept New Baseline** to promote `v2`.

---

## Quick Start

**Zero-Docker Test Suite (Fastest verification):**

```powershell
cd backend
./mvnw.cmd -B test    # Runs unit & H2 integration tests — zero Docker, zero cloud keys
```

```bash
cd frontend
npm ci && npm run typecheck && npm run build
```

**Full Local Run (Cloud Free-Tier Backends):**

- Copy `.env.example` to `.env` and fill Neon Postgres (`NEON_JDBC_URL` + `NEON_DIRECT_JDBC_URL`), Upstash Redis (`UPSTASH_REDIS_URL`), Aiven Kafka (`AIVEN_KAFKA_*` + CA cert downloaded from Aiven to `certs/ca.pem`), JWT/AES keys, and optional Resend/Gemini keys.
- Run backend (`./mvnw.cmd spring-boot:run`) and frontend (`npm run dev` on `http://localhost:5173`, proxying `/api` to `localhost:8080`).

**Docker Compose (`compose.yaml` / `compose.prod.yaml`):**

- Use `compose.yaml` (observability stack with `otel-lgtm`) or `compose.prod.yaml` + `deploy/Caddyfile` for self-hosted VPS deployment. **Note:** Stateful data planes (Neon, Upstash, Aiven) remain on managed free tiers.

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Backend** | Java 21 LTS (Virtual Threads), Spring Boot `4.2.0`, Spring Security `7.2`, Hibernate `7.4` (`hibernate-vector`), Flyway (`V1`–`V7`), Resilience4j `2.4.0`, Jackson `3.1` |
| **Frontend** | React `19.3`, Vite `8.4`, TypeScript `7.0`, Tailwind CSS `4.3`, React Router `8.5`, TanStack Query `5.108`, Zustand `5.1`, Zod `4.6` |
| **Cloud & Infra** | Neon Postgres + `pgvector`, Upstash Redis (`rediss://`), Aiven Kafka (`SASL_SSL`), Resend `4.33`, Google GenAI `2.6`, Grafana Cloud (OTLP), Vercel + Render |

---

## Honest Limitations

- **Zero raw payload storage:** By design, SilentCore strips all JSON values before persisting baselines or calling Gemini; it cannot debug value-level business bugs (e.g., wrong price calculation where type stays `number`).
- **Free-tier backend sleep:** The live demo backend on Render Free spins down after ~15m of idle time; continuous 24/7 scheduling requires an always-on VM/VPS (`compose.prod.yaml` + `deploy/Caddyfile`).
- **GitHub OAuth2:** Temporarily hidden on the live login screen; Google OAuth2 and Email/Password are active.
- **Internal identifiers:** Java packages (`com.pulseguard.*`) and env var prefixes (`PULSEGUARD_*`) retain the original codename to avoid breaking deployments and active configs.

---

## Documentation Index

- [Full Documentation Index](docs/README.md)
- [Illustrated Walkthrough Guide](docs/guide/pulseguard-illustrated-guide.md)
- [Architecture & Contracts](docs/architecture/02-architecture-and-contracts.md)
- [Research & Version Lock](docs/architecture/01-research-verification.md)
- [v2 Master Plan](docs/roadmap/01-v2-master-plan.md) · [Hosting Ops Runbook](docs/roadmap/hosting-ops-runbook.md) · [Neon Recovery](docs/roadmap/neon-ops-and-recovery.md)
- [Feature Specification](docs/specs/001-silent-failure-monitor/spec.md) · [REST & Kafka Contracts](docs/specs/001-silent-failure-monitor/contracts/rest-and-events.md)

---

## License

[MIT License](LICENSE) © 2026 Sumeet Kanhiya.
