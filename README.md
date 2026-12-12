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

PulseGuard is engineered using **GitHub Spec Kit** with every library version and cloud constraint verified before implementation:

- [Research & Live Verification Lock](docs/01-research-verification.md)
- [Technical Architecture & Shared Catalog](docs/02-architecture-and-contracts.md)
- [Project Constitution](.specify/memory/constitution.md)
- [Feature Specification](specs/001-silent-failure-monitor/spec.md)
- [Implementation Plan](specs/001-silent-failure-monitor/plan.md)
- [Canonical Data Model](specs/001-silent-failure-monitor/data-model.md)
- [REST & Kafka Event Contracts](specs/001-silent-failure-monitor/contracts/rest-and-events.md)
- [Swarm-Ready Task Graph](specs/001-silent-failure-monitor/tasks.md)
- [Quickstart & Validation Guide](specs/001-silent-failure-monitor/quickstart.md)

---

## Project Status

- [x] Stage 1: Research, Verification & Architecture Lock (`docs/01-research-verification.md`)
- [x] Stage 2: Full Spec Kit Blueprint, Contracts & Swarm Task Graph
- [x] Stage 3: Cloud Free-Tier Infrastructure Provisioned (Neon, Upstash, Aiven Kafka, Resend, Gemini)
- [ ] Stage 4: Implementation (`T001`–`T029`)

---

## License

This project is licensed under the [MIT License](LICENSE).
