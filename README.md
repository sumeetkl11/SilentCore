# PulseGuard

> **The API & website monitor that catches `200 OK` lies and keeps free-tier deployments warm.**

PulseGuard is a full-stack API uptime, **Silent Failure / Schema Drift Detection**, and **10-Minute Keep-Alive** monitoring platform built with **Java 21 + Spring Boot 4.2** and **React 19 + TypeScript 7**.

Standard uptime monitors only check whether an endpoint returns `200 OK`. When a third-party or production API silently drops a required JSON field, flips a data type, or serves an HTML error page with status `200`, downstream apps break while traditional monitors stay green. PulseGuard infers a **value-free structural JSON schema baseline** automatically (zero PII stored), flags breaking drift immediately, deduplicates alerts, and optionally explains the exact diff using Google Gemini grounded on your own past-incident history.

---

## Core v1 Capabilities

- **Zero-Config Silent Failure Detection:** Learns a value-free JSON structural AST over `5` consecutive `2xx` responses, tolerates empty arrays (`[]`) and optional fields (`presenceRatio < 1.0`), classifies drift into `INFO` / `WARNING` / `BREAKING`, and supports 1-click **Accept New Baseline**.
- **10-Minute Keep-Alive Preset & Anti-Flapping:** Built-in `KEEP_ALIVE_10M` (`600s`) preset for keeping personal free-tier web deployments warm, paired with a 4-state anti-flapping lifecycle (`UP -> DEGRADED -> CONFIRMED_DOWN -> RECOVERED`) and TLS certificate expiry countdown.
- **Security by Design:** DNS-resolved **SSRF Guard** (blocks loopback, RFC1918 private ranges, and `169.254.169.254` cloud metadata post-DNS resolution, disables redirects, caps reads at `1 MB`), **AES-256-GCM** encrypted custom monitor headers, stateless **Nimbus JWT + rotating SHA-256 refresh tokens**, and zero raw payload persistence.
- **Low-Noise Alerting & Chaos Simulator:** Personal email alerts (**Resend**) and webhook alerts protected by **Upstash Redis** `15m` cooldown locks and **Resilience4j** Circuit Breakers, plus a built-in controllable **Chaos Target API** (`/api/v1/chaos/*`) for live outage and schema-break demonstrations.
- **Side-Project Quota Protection:** Global **Background Scheduler Pause/Resume** switch, write-on-state-change Redis discipline, `3` Kafka topics, `48h` raw check retention with hourly rollups, and bounded-cardinality OTLP metrics pushed to **Grafana Cloud**.
- **Optional Grounded AI & Incident Memory:** Uses **Google Gemini (`com.google.genai`)** strictly grounded on before/after structural diffs, embeds resolved incident notes in **Neon `pgvector` (`768d`)**, and logs token usage, cache hits, latency, and estimated USD cost. Core monitoring runs 100% deterministically even without an AI key.

---

## Architecture Overview

```mermaid
flowchart TD
    UI["React 19 + Vite 8 + Tailwind 4 + TanStack Query + Zustand"] --> API["Spring Boot 4.2.0 (Java 21 Virtual Threads)"]
    API --> PG[("Neon PostgreSQL + pgvector")]
    API --> Redis[("Upstash Redis (TLS rediss://)")]
    API --> Kafka["Aiven Apache Kafka (SASL_SSL, 3 Topics)"]
    Kafka --> Consumers["State Machine · Drift Classifier · Rollups · Alerts · Optional Gemini AI"]
    Consumers --> Resend["Resend Email / Webhooks (Resilience4j CB)"]
    Consumers --> Gemini["Google Gemini API (Explainer + 768d Embeddings)"]
    API -->|OTLP Push| Grafana["Grafana Cloud Free"]
```

---

## Verified Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Backend** | Java 21 LTS (Virtual Threads), Spring Boot `4.2.0`, Spring Security `7.2` (Nimbus JWT), Jackson `3.1`, Hibernate `7.4` (`hibernate-vector`), Flyway, Resilience4j `2.4.0` (`spring-boot4`), Spring Boot OpenTelemetry |
| **Frontend** | React `19.3`, Vite `8.4`, TypeScript `7.0`, Tailwind CSS `4.3` (`@tailwindcss/vite`), React Router `8.5`, TanStack Query `5`, Zustand `5`, Zod `4` |
| **Cloud Data & Ops** | Neon Free (`PostgreSQL + pgvector`), Upstash Redis Free (`rediss://`), Aiven Free Apache Kafka (`SASL_SSL`), Resend Java SDK `4.33`, Google Gen AI Java SDK `2.6`, Grafana Cloud Free (OTLP) |

---

## Documentation & Spec-Driven Blueprint

PulseGuard is engineered using **GitHub Spec Kit** with every library version and cloud constraint verified before implementation. See the [Documentation Index](docs/README.md) for the full layout:

- [Documentation Index](docs/README.md)
- [Research & Live Verification Lock](docs/architecture/01-research-verification.md)
- [Technical Architecture & Shared Catalog](docs/architecture/02-architecture-and-contracts.md)
- [Future Plans & Roadmap](future_plans.md)
- [Project Constitution](.specify/memory/constitution.md)
- [Feature Specification](docs/specs/001-silent-failure-monitor/spec.md)
- [Implementation Plan](docs/specs/001-silent-failure-monitor/plan.md)
- [Canonical Data Model](docs/specs/001-silent-failure-monitor/data-model.md)
- [REST & Kafka Event Contracts](docs/specs/001-silent-failure-monitor/contracts/rest-and-events.md)
- [Swarm-Ready Task Graph](docs/specs/001-silent-failure-monitor/tasks.md)
- [Quickstart & Validation Guide](docs/specs/001-silent-failure-monitor/quickstart.md)

---

## Running Locally (`D:` Storage Safe)

### Backend (`backend/` — Java 21 + Spring Boot 4.2.0)

```powershell
cd D:\codes\PulseGuard\backend
$env:MAVEN_USER_HOME = "D:\software\Installed\.m2"
.\mvnw.cmd -B test
```

- Run unit and H2 integration tests with zero Docker and zero cloud keys required via `application-test.yaml`.
- Export provisioned environment variables from `.env` (git-ignored) before running `.\mvnw.cmd spring-boot:run` against Neon Postgres (`pgvector`), Upstash Redis, Aiven Kafka, Resend, and optional Gemini.

### Frontend (`frontend/` — React 19.3 + Vite 8.4 + Tailwind 4.3)

```powershell
cd D:\codes\PulseGuard\frontend
npm run typecheck
npm run build
npm run dev
```

- Dev server listens on `http://localhost:5173` and proxies `/api` requests to `http://localhost:8080`.
- Optional Docker volumes in [compose.yaml](compose.yaml) target `D:\DockerData` to keep `C:` free.

## Chaos Simulator Demo Flow

1. Register/sign in at `/register` and open **Chaos Simulator** (`/chaos`) to copy `/api/v1/chaos/target`.
2. Create a monitor pointing to `/api/v1/chaos/target` and run `5` **Check Now** probes under `HEALTHY_JSON` to lock baseline `v1`.
3. Switch Chaos mode to `SCHEMA_BREAK_MISSING_FIELD` or `SCHEMA_BREAK_TYPE_FLIP` and trigger **Check Now**.
4. Open the resulting `SCHEMA_DRIFT` incident (`/incidents/:id`) to inspect the value-free diff, run Gemini Drift Explainer (when `GOOGLE_API_KEY` is set), and click **Accept New Baseline** to promote `v2`.

---

## Project Status

- [x] Stage 1: Research, Verification & Architecture Lock (`docs/architecture/01-research-verification.md`)
- [x] Stage 2: Full Spec Kit Blueprint, Contracts & Swarm Task Graph
- [x] Stage 3: Cloud Free-Tier Infrastructure Provisioned (Neon, Upstash, Aiven Kafka, Resend, Gemini)
- [x] Stage 4: Parallel Swarm Implementation (`T001`–`T029` complete & verified)

---

## License

This project is licensed under the [MIT License](LICENSE).
