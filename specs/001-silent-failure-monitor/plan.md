# Implementation Plan: PulseGuard — Silent Failure Detection & Keep-Alive Uptime Monitor

> **For agentic workers:** REQUIRED SUB-SKILL: Use `/swarm` + `/boost` or `speckit-implement` / `superpowers:subagent-driven-development` to implement [`tasks.md`](./tasks.md) batch-by-batch after user setup sign-off.

**Branch**: `001-silent-failure-monitor` | **Date**: 2026-12-12 | **Spec**: [spec.md](./spec.md)

**Note**: Grounded exclusively on [`docs/01-research-verification.md`](../../docs/01-research-verification.md) and governed by [`.specify/memory/constitution.md`](../../.specify/memory/constitution.md).

## Summary

Build **PulseGuard**, a personal side-project and portfolio-grade API & website monitoring platform whose core identity is **Silent Failure Detection** (*catching `200 OK` JSON structural drift without storing raw PII values*) combined with **10-Minute Keep-Alive** pinging (`600s` preset), anti-flapping uptime verification, personal **Resend** email + webhook alerts, a built-in **Chaos Simulator**, and optional grounded **Google Gemini** drift explanations + `pgvector` past-incident memory. Implemented as a low-LOC **Java 21 + Spring Boot `4.2.0`** modular monolith paired with a **React `19.3.1` + Vite `8.4.2` + Tailwind CSS `4.3.5` + React Router `8.5.4` + TanStack Query `5.108.7` + Zustand `5.1.0`** SPA, backed by cloud free tiers (**Neon**, **Upstash**, **Aiven**, **Grafana Cloud**, **Resend**) with all local caches/Docker redirected to `D:`.

## Global Constraints

- **Runtime Floors**: `OpenJDK 21.0.13.1 LTS` (`spring.threads.virtual.enabled=true`), `Node.js v26.13.0` (`>= 22` required by React Router v8), `TypeScript 7.0.2`.
- **Locked Backend Versions**: `org.springframework.boot:spring-boot-starter-parent:4.2.0`, Jackson 3 (`tools.jackson.databind.*`), `spring-boot-starter-webmvc`, `spring-boot-starter-restclient`, `spring-boot-starter-flyway` + `org.flywaydb:flyway-database-postgresql`, `spring-boot-starter-security-oauth2-resource-server` (Nimbus JWT), `org.hibernate.orm:hibernate-vector` (`7.4.15.Final` BOM), `io.github.resilience4j:resilience4j-spring-boot4:2.4.0` + `spring-boot-starter-aspectj`, `spring-boot-starter-opentelemetry`, `com.resend:resend-java:4.33.0`, `com.google.genai:google-genai:2.6.0`.
- **Locked Frontend Versions**: `react@19.3.1`, `react-dom@19.3.1`, `vite@8.4.2`, `tailwindcss@4.3.5`, `@tailwindcss/vite@4.3.5`, `react-router@8.5.4` (never `react-router-dom`), `@tanstack/react-query@5.108.7`, `zustand@5.1.0`, `zod@4.6.7`, `lucide-react@1.90.0`.
- **File Size & Ownership Rule**: Target `<= 200 LOC` per file (`250 LOC` ceiling). Parallel tasks in `tasks.md` MUST own strictly disjoint file paths.
- **Storage & Cloud Budget Rule**: Workspace at `D:\codes\PulseGuard`, caches at `D:\caches\*`, future Docker disk at `D:\DockerData` (protecting `C:` `16.31 GB` free). Max `3` Aiven Kafka topics, write-on-change Upstash Redis, `15m` Resend cooldown, bounded OTLP tags, and global pauseable scheduler (`FR-013`).

## Review Focus

1. **DNS Rebinding / IPv6-Mapped IPv4 SSRF Bypass** (`::ffff:127.0.0.1` or `::ffff:169.254.169.254` resolving after URL creation) -> Exercised by `SsrfGuardTest` verifying post-resolution `InetAddress` byte checks and disabled HTTP redirects (`US1`).
2. **Polymorphic / Empty-Array / HTML-on-`200 OK` Responses** (`{"items": []}` on page 2, or upstream CDN returning `200 OK` maintenance HTML) -> Exercised by `SchemaInfererTest` & `SchemaDriftClassifierTest` (`ARRAY_UNKNOWN` = non-breaking; non-JSON when JSON baseline active = `BREAKING`) (`US2`).
3. **Alert Storm Under Continuous Outage or Down Resend Endpoint** -> Exercised by `AlertCooldownAndCircuitTest` verifying Redis `SET NX EX` 15m suppression and Resilience4j `CIRCUIT_OPEN` fallback without blocking check consumers (`US3`).
4. **Refresh Token Replay / Stale Tab Race** -> Exercised by `AuthRefreshRotationTest` verifying SHA-256 token rotation and revocation on reuse (`Phase 2` / `US4`).
5. **Missing `GOOGLE_API_KEY` or Gemini Rate Limit (`429`)** -> Exercised by `GeminiGracefulDegradationTest` proving deterministic drift incidents, UI views, and Resend alerts succeed 100% when AI is disabled or fails (`US5`).

---

## Technical Context

**Language/Version**: Java `21` (`OpenJDK 21.0.13.1 LTS`) + TypeScript `7.0.2` (`Node.js v26.13.0`)

**Primary Dependencies**: Spring Boot `4.2.0` (`webmvc`, `data-jpa`, `flyway`, `security-oauth2-resource-server`, `kafka`, `data-redis`, `opentelemetry`, `aspectj`), Hibernate Vector `7.4.15.Final`, Resilience4j `2.4.0` (`spring-boot4`), Resend Java `4.33.0`, Google Gen AI Java `2.6.0`; React `19.3.1`, Vite `8.4.2`, Tailwind CSS `4.3.5`, React Router `8.5.4`, TanStack Query `5.108.7`, Zustand `5.1.0`, Zod `4.6.7`.

**Storage**: Neon Free PostgreSQL 16+ with `pgvector` (`768`-dim HNSW cosine index) + Upstash Redis Free (`rediss://` TLS) + Aiven Free Apache Kafka (`SASL_SSL`, 3 topics).

**Testing**: JUnit 5 + Spring Boot 4 modular `-test` starters (`@MockitoBean`, `@AutoConfigureMockMvc`, H2 for fast Docker-free slice tests) + TypeScript compiler (`tsc --noEmit`) & Vite production build verification; optional Docker/Neon-branch integration profile.

**Target Platform**: Local Windows 11 developer workstation (`D:\codes\PulseGuard`) + optional single Linux container (`eclipse-temurin:21-jre-alpine` on `D:\DockerData`).

**Project Type**: Full-stack web application (`backend/` REST API + Virtual-Thread worker; `frontend/` React SPA).

**Performance Goals**: Dashboard summary API `< 150ms` p95 (with `15s` Redis read-cache); `100` concurrent Virtual-Thread monitor probes within `< 250 MB` JVM heap; Chaos demo break-to-dashboard visibility `< 15s`.

**Constraints**: Zero raw response payload persistence; `1 MB` max probe read; `30s` minimum monitor interval (`600s` for Keep-Alive preset); `< 10,000` active OTLP metric series; `<= 250 LOC` per source file.

**Scale/Scope**: Personal side-project & portfolio scale (`1–10` users, up to `25` monitors/user, `6` dashboard views, `12` DB tables, `3` Kafka topics).

## Constitution Check

*GATE: Evaluated before Phase 0 research and re-verified after Phase 1 design (`data-model.md`, `contracts/rest-and-events.md`, `docs/02-architecture-and-contracts.md`).*

| Principle | Pre-Design Status | Post-Design Status | Evidence |
| :--- | :---: | :---: | :--- |
| **I. Low-LOC Modularity (`<= 200` target / `250` max)** | PASS | PASS | Domain-split package tree below isolates every entity, service, controller, and UI widget into focused files. |
| **II. Reusable Shared Primitives First** | PASS | PASS | Shared backend (`common/*`) & frontend (`src/shared/*`) catalogs locked in `docs/02-architecture-and-contracts.md`. |
| **III. Verified Stack & Zero Legacy Hallucination** | PASS | PASS | 100% aligned with `docs/01-research-verification.md` (Boot `4.2.0`, Jackson 3, Nimbus JWT, RR `8.5.4`, Tailwind `4.3.5`). |
| **IV. SSRF, AES-GCM & Value-Free Inspection** | PASS | PASS | `SsrfGuard`, `AesGcmCryptoService`, and value-free `SchemaBaseline.schemaAst` enforced in `data-model.md` & contracts. |
| **V. Cloud Free-Tier Quota & `D:` Storage Hygiene** | PASS | PASS | `SchedulerSetting.schedulerEnabled`, 3 Kafka topics, 15m Resend cooldown, bounded OTLP tags, and `D:` cache setup in `quickstart.md`. |
| **VI. Deterministic Verification & Swarm Isolation** | PASS | PASS | Docker-free `./mvnw.cmd test` unit tests + disjoint parallel file ownership verified in `tasks.md`. |

## Project Structure

### Documentation (this feature)

```text
docs/
├── 01-research-verification.md          # Stage 1 locked source of truth
└── 02-architecture-and-contracts.md     # Full architecture diagrams & shared component catalog

.specify/
├── feature.json                         # Active feature pointer
└── memory/
    └── constitution.md                  # Non-negotiable project constitution (v1.0.0)

specs/001-silent-failure-monitor/
├── spec.md                              # Technology-agnostic requirements & user stories
├── plan.md                              # This implementation plan
├── research.md                          # Phase 0 consolidated technical decisions
├── data-model.md                        # Canonical entities, field constraints & state machines
├── quickstart.md                        # D:-drive storage protection, env setup & validation scenarios
├── contracts/
│   └── rest-and-events.md               # REST API endpoints, RFC 7807 errors & 3 Kafka event contracts
├── checklists/
│   ├── requirements.md                  # Built-in spec quality validation checklist
│   └── architecture-security-quality.md # Reviewer requirements-quality unit-test checklist
└── tasks.md                             # Swarm/Boost-ready atomic task graph with parallel batches
```

### Source Code (repository root: `D:\codes\PulseGuard`)

```text
backend/
├── mvnw / mvnw.cmd
├── pom.xml
└── src/
    ├── main/
    │   ├── java/com/pulseguard/
    │   │   ├── PulseGuardApplication.java
    │   │   ├── common/          # ProblemDetail handler, AesGcmCryptoService, SsrfGuard, ClockConfig, MetricsTags
    │   │   ├── auth/            # User, RefreshSession, NimbusJwtConfig, AuthService, AuthController
    │   │   ├── scheduler/       # SchedulerSetting, SchedulerControlService, SchedulerController
    │   │   ├── monitor/         # Monitor entity/repo, MonitorService, MonitorController, DTO records
    │   │   ├── checker/         # CheckResult, CheckRollup, LeaseWorker, SafeHttpProber, StateMachineConsumer, RollupService
    │   │   ├── drift/           # SchemaBaseline, SchemaAstNode, SchemaInferer, SchemaDriftClassifier, DriftConsumer
    │   │   ├── incident/        # Incident, IncidentService, IncidentController
    │   │   ├── alert/           # AlertChannel, AlertDelivery, CooldownService, ResendEmailClient, WebhookAlertClient, AlertConsumer
    │   │   ├── ai/              # IncidentMemory, AiUsageLog, GeminiClientAdapter, DriftExplainerService, IncidentMemoryService, AiController
    │   │   └── chaos/           # ChaosStateService, ChaosController (/api/v1/chaos/*)
    │   └── resources/
    │       ├── application.yaml
    │       ├── application-test.yaml
    │       └── db/migration/
    │           ├── V1__core_auth_and_monitors.sql
    │           ├── V2__checks_baselines_and_incidents.sql
    │           └── V3__alerts_ai_and_pgvector.sql
    └── test/
        └── java/com/pulseguard/
            ├── common/          # SsrfGuardTest, AesGcmCryptoServiceTest
            ├── auth/            # AuthRefreshRotationTest
            ├── checker/         # MonitorStateMachineTest, SafeHttpProberTest
            ├── drift/           # SchemaInfererTest, SchemaDriftClassifierTest
            ├── alert/           # AlertCooldownAndCircuitTest
            └── ai/              # GeminiGracefulDegradationTest

frontend/
├── package.json
├── tsconfig.json
├── vite.config.ts
├── index.html
└── src/
    ├── main.tsx
    ├── index.css                # @import "tailwindcss";
    ├── router.tsx               # react-router v8 declarative/data routes + ProtectedRoute
    ├── shared/
    │   ├── api/                 # apiClient.ts (401 refresh retry), queryKeys.ts, types.ts
    │   ├── store/               # authStore.ts (Zustand), uiStore.ts (Zustand)
    │   └── ui/                  # AppShell.tsx, StatusBadge.tsx, SeverityBadge.tsx, StatCard.tsx, JsonSchemaDiffView.tsx, EmptyState.tsx, ConfirmDialog.tsx
    └── features/
        ├── auth/                # LoginPage.tsx, RegisterPage.tsx, ProtectedRoute.tsx
        ├── monitors/            # MonitorsPage.tsx, MonitorFormModal.tsx (10m Keep-Alive preset), MonitorDetailPage.tsx, useMonitors.ts
        ├── incidents/           # IncidentsPage.tsx, IncidentDetailPage.tsx (diff + Accept Baseline + AI panel), useIncidents.ts
        ├── alerts/              # AlertChannelsPage.tsx, useAlertChannels.ts
        ├── chaos/               # ChaosSimulatorPage.tsx, useChaos.ts
        └── ai-usage/            # AiObservabilityPage.tsx, useAiUsage.ts
```

**Structure Decision**: Web application two-folder root layout (`backend/` + `frontend/`) plus root `.env.example` and optional `compose.yaml` (strictly for `D:\DockerData` local OTel/packaging when needed). Every domain feature owns its own subpackage/folder so parallel `/swarm` workers can build `drift`, `checker`, `alert`, `ai`, and `chaos` modules simultaneously without file collisions.

## Complexity Tracking

No Constitution violations exist; no complexity waivers required.
