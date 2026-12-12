---
description: "Swarm & Boost-ready task list for PulseGuard (001-silent-failure-monitor)"
---

# Tasks: PulseGuard — Silent Failure Detection & Keep-Alive Uptime Monitor

**Input**: Design documents from `/specs/001-silent-failure-monitor/` and `/docs/01-research-verification.md`, `/docs/02-architecture-and-contracts.md`

**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/rest-and-events.md`, `.specify/memory/constitution.md`

**Tests**: Deterministic unit/slice tests are INCLUDED per Constitution Principle VI (`./mvnw.cmd test` runs with zero Docker and zero live cloud keys).

**Organization**: Tasks follow strict Spec Kit checklist format (`- [ ] T### [P?] [Story?] Description with exact file path`) and are sub-grouped into **Swarm-Safe Parallel Batches** where no two `[P]` tasks in the same batch ever touch the same file.

## Format: `[ID] [P?] [Story?] Description`

- **[P]**: `Parallel-Safe: Yes` within its batch (disjoint `Owned Files`, no incomplete intra-batch dependency)
- **[Story]**: `[US1]`..`[US5]` (present ONLY on User Story phases, omitted on Setup, Foundational, and Polish phases)

---

## Phase 1: Setup (Shared Infrastructure & `D:` Storage Scaffolding)

**Purpose**: Initialize backend and frontend skeletons on `D:\codes\PulseGuard` with exact verified versions from `docs/01-research-verification.md`.

### Batch S1 (Sequential Root Config)
- [X] T001 Create root `.gitignore`, `.env.example`, and optional `D:\DockerData`-targeted `compose.yaml` in `D:\codes\PulseGuard\.gitignore`, `D:\codes\PulseGuard\.env.example`, and `D:\codes\PulseGuard\compose.yaml`
  - `Owned Files`: `.gitignore`, `.env.example`, `compose.yaml` | `Dependencies`: None | `Parallel-Safe`: No | `Exact Verification Check`: Confirm `.env.example` lists all cloud keys with placeholder values only (`0` real secrets) and `.agents/` + `.env` are git-ignored.

### Batch S2 (Parallel Project Scaffolds — Disjoint Backend vs Frontend Trees)
- [X] T002 [P] Initialize Spring Boot `4.2.0` Maven Wrapper project (`Java 21`, Jackson 3, `webmvc`, `restclient`, `data-jpa`, `flyway` + `flyway-database-postgresql`, `security-oauth2-resource-server`, `kafka`, `data-redis`, `opentelemetry`, `aspectj`, `hibernate-vector`, `resilience4j-spring-boot4:2.4.0`, `resend-java:4.33.0`, `google-genai:2.6.0`, `@MockitoBean` test starters) in `backend/pom.xml`, `backend/mvnw.cmd`, `backend/src/main/java/com/pulseguard/PulseGuardApplication.java`, `backend/src/main/resources/application.yaml`, and `backend/src/main/resources/application-test.yaml`
  - `Owned Files`: `backend/pom.xml`, `backend/mvnw*`, `backend/.mvn/**`, `backend/src/main/java/com/pulseguard/PulseGuardApplication.java`, `backend/src/main/resources/application*.yaml` | `Dependencies`: T001 | `Parallel-Safe`: Yes (with T003) | `Exact Verification Check`: `.\mvnw.cmd test-compile` exits `0` using `D:\caches\.m2` repository; zero `spring-boot-starter-web`, `jjwt`, or `resilience4j-spring-boot3` dependencies present.
- [X] T003 [P] Initialize React `19.3.1` + Vite `8.4.2` + TypeScript `7.0.2` + Tailwind CSS `4.3.5` (`@tailwindcss/vite`) + React Router `8.5.4` (`"react-router"`) + TanStack Query `5.108.7` + Zustand `5.1.0` + Zod `4.6.7` + Lucide React `1.90.0` project in `frontend/package.json`, `frontend/tsconfig.json`, `frontend/vite.config.ts`, `frontend/index.html`, `frontend/src/index.css`, and `frontend/src/main.tsx`
  - `Owned Files`: `frontend/package.json`, `frontend/tsconfig.json`, `frontend/vite.config.ts`, `frontend/index.html`, `frontend/src/index.css`, `frontend/src/main.tsx` | `Dependencies`: T001 | `Parallel-Safe`: Yes (with T002) | `Exact Verification Check`: `npm run typecheck` and `npm run build` exit `0`; `package.json` contains `"react-router"` and zero `"react-router-dom"` or `tailwind.config.js`.

---

## Phase 2: Foundational (Blocking Prerequisites & Shared Reusable Catalog)

**Purpose**: Database migrations, shared security/error/telemetry primitives, auth token rotation, and shared frontend primitives that block all user stories.

### Batch F1 (Sequential Flyway Schema Migrations — Canonical `data-model.md` DDL)
- [X] T004 Create Flyway migration `V1__core_auth_and_monitors.sql` in `backend/src/main/resources/db/migration/V1__core_auth_and_monitors.sql` defining `users`, `refresh_sessions`, `scheduler_settings`, and `monitors` tables per `data-model.md` (`User.id`, `User.email`, `User.passwordHash`, `User.displayName`, `User.monitorQuota`, `User.createdAt`, `RefreshSession.id`, `RefreshSession.userId`, `RefreshSession.tokenHash`, `RefreshSession.expiresAt`, `RefreshSession.revokedAt`, `SchedulerSetting.userId`, `SchedulerSetting.schedulerEnabled`, `SchedulerSetting.updatedAt`, `Monitor.id`, `Monitor.userId`, `Monitor.name`, `Monitor.targetUrl`, `Monitor.httpMethod`, `Monitor.requestBody`, `Monitor.encryptedHeaders`, `Monitor.headerNamesPreview`, `Monitor.presetMode`, `Monitor.intervalSeconds`, `Monitor.degradedLatencyMs`, `Monitor.timeoutMs`, `Monitor.driftDetectionEnabled`, `Monitor.healthState`, `Monitor.consecutiveFailures`, `Monitor.sslDaysRemaining`, `Monitor.paused`, `Monitor.nextCheckAt`, `Monitor.leaseUntil`)
  - `Owned Files`: `backend/src/main/resources/db/migration/V1__core_auth_and_monitors.sql` | `Dependencies`: T002 | `Parallel-Safe`: No | `Exact Verification Check`: SQL syntax & Flyway checksum validation pass against PostgreSQL/H2 test profile.
- [X] T005 Create Flyway migrations `V2__checks_baselines_and_incidents.sql` and `V3__alerts_ai_and_pgvector.sql` in `backend/src/main/resources/db/migration/V2__checks_baselines_and_incidents.sql` and `backend/src/main/resources/db/migration/V3__alerts_ai_and_pgvector.sql` per `data-model.md` (`CheckResult.id`, `CheckResult.monitorId`, `CheckResult.statusCode`, `CheckResult.latencyMs`, `CheckResult.outcome`, `CheckResult.driftSeverity`, `CheckResult.errorCode`, `CheckResult.checkedAt`, `CheckRollup.bucketHour`, `CheckRollup.totalChecks`, `CheckRollup.successChecks`, `CheckRollup.p95LatencyMs`, `SchemaBaseline.id`, `SchemaBaseline.monitorId`, `SchemaBaseline.version`, `SchemaBaseline.sampleCount`, `SchemaBaseline.schemaAst`, `SchemaBaseline.fingerprintSha256`, `SchemaBaseline.active`, `Incident.id`, `Incident.monitorId`, `Incident.userId`, `Incident.kind`, `Incident.severity`, `Incident.status`, `Incident.summary`, `Incident.structuralDiff`, `Incident.candidateSchemaAst`, `Incident.aiExplanation`, `Incident.resolutionNote`, `IncidentMemory.id`, `IncidentMemory.incidentId`, `IncidentMemory.userId`, `IncidentMemory.memoryText`, `IncidentMemory.embedding`, `AlertChannel.id`, `AlertChannel.userId`, `AlertChannel.channelType`, `AlertChannel.destination`, `AlertChannel.cooldownMinutes`, `AlertChannel.enabled`, `AlertDelivery.deliveryStatus`, `AiUsageLog.operationType`, `AiUsageLog.modelName`, `AiUsageLog.promptTokens`, `AiUsageLog.completionTokens`, `AiUsageLog.latencyMs`, `AiUsageLog.cacheHit`, `AiUsageLog.estimatedCostUsd`)
  - `Owned Files`: `backend/src/main/resources/db/migration/V2__checks_baselines_and_incidents.sql`, `backend/src/main/resources/db/migration/V3__alerts_ai_and_pgvector.sql` | `Dependencies`: T004 | `Parallel-Safe`: No | `Exact Verification Check`: Verify partial unique index on `schema_baselines(monitor_id) WHERE active = true` and `vector(768)` HNSW cosine index DDL exist.

### Batch F2 (Parallel Shared Backend & Frontend Primitives — 5 Disjoint File Owners)
- [X] T006 [P] Implement RFC 7807 error handling, security actor helper, and bounded-cardinality OTLP meter factory in `backend/src/main/java/com/pulseguard/common/PulseGuardException.java`, `backend/src/main/java/com/pulseguard/common/GlobalExceptionHandler.java`, `backend/src/main/java/com/pulseguard/common/SecurityActor.java`, and `backend/src/main/java/com/pulseguard/common/TelemetryMeters.java` (`FR-019`)
  - `Owned Files`: `backend/src/main/java/com/pulseguard/common/PulseGuardException.java`, `backend/src/main/java/com/pulseguard/common/GlobalExceptionHandler.java`, `backend/src/main/java/com/pulseguard/common/SecurityActor.java`, `backend/src/main/java/com/pulseguard/common/TelemetryMeters.java` | `Dependencies`: T002 | `Parallel-Safe`: Yes | `Exact Verification Check`: Confirm `TelemetryMeters` forbids high-cardinality `url`/`monitorId` tags and `GlobalExceptionHandler` emits `application/problem+json`.
- [ ] T007 [P] Implement AES-256-GCM header encryption and DNS-resolved SSRF guard with unit tests in `backend/src/main/java/com/pulseguard/common/AesGcmCryptoService.java`, `backend/src/main/java/com/pulseguard/common/SsrfGuard.java`, `backend/src/test/java/com/pulseguard/common/AesGcmCryptoServiceTest.java`, and `backend/src/test/java/com/pulseguard/common/SsrfGuardTest.java` (`FR-003`, `FR-004`)
  - `Owned Files`: `backend/src/main/java/com/pulseguard/common/AesGcmCryptoService.java`, `backend/src/main/java/com/pulseguard/common/SsrfGuard.java`, `backend/src/test/java/com/pulseguard/common/*Test.java` | `Dependencies`: T002 | `Parallel-Safe`: Yes | `Exact Verification Check`: `.\mvnw.cmd -Dtest=AesGcmCryptoServiceTest,SsrfGuardTest test` passes, rejecting `127.0.0.1`, `10.0.0.1`, `169.254.169.254`, `::1`, and `::ffff:169.254.169.254`.
- [ ] T008 [P] Implement Spring Security `7.2` Nimbus JWT auth & SHA-256 rotating refresh sessions (`FR-001`) in `backend/src/main/java/com/pulseguard/auth/UserEntity.java`, `backend/src/main/java/com/pulseguard/auth/RefreshSessionEntity.java`, `backend/src/main/java/com/pulseguard/auth/UserRepository.java`, `backend/src/main/java/com/pulseguard/auth/RefreshSessionRepository.java`, `backend/src/main/java/com/pulseguard/auth/NimbusSecurityConfig.java`, `backend/src/main/java/com/pulseguard/auth/AuthService.java`, `backend/src/main/java/com/pulseguard/auth/AuthController.java`, and `backend/src/test/java/com/pulseguard/auth/AuthRefreshRotationTest.java` citing `data-model.md` (`User.id`, `User.email`, `User.passwordHash`, `User.displayName`, `User.monitorQuota`, `User.createdAt`, `RefreshSession.id`, `RefreshSession.userId`, `RefreshSession.tokenHash`, `RefreshSession.expiresAt`, `RefreshSession.revokedAt`)
  - `Owned Files`: `backend/src/main/java/com/pulseguard/auth/**`, `backend/src/test/java/com/pulseguard/auth/**` | `Dependencies`: T005, T006 | `Parallel-Safe`: Yes | `Exact Verification Check`: `.\mvnw.cmd -Dtest=AuthRefreshRotationTest test` passes register, login, refresh rotation, and replay-revocation cases.
- [X] T009 [P] Implement frontend shared DTO types, TanStack Query key factory, Zustand `5.1` auth/UI stores, and auto-refreshing `apiClient` in `frontend/src/shared/api/types.ts`, `frontend/src/shared/api/queryKeys.ts`, `frontend/src/shared/store/authStore.ts`, `frontend/src/shared/store/uiStore.ts`, and `frontend/src/shared/api/apiClient.ts`
  - `Owned Files`: `frontend/src/shared/api/**`, `frontend/src/shared/store/**` | `Dependencies`: T003 | `Parallel-Safe`: Yes | `Exact Verification Check`: `npm run typecheck` exits `0` with strict TS7 null checks.
- [X] T010 [P] Implement reusable UI components (`StatusBadge`, `SeverityBadge`, `StatCard`, `JsonSchemaDiffView`, `EmptyState`, `ConfirmDialog`) in `frontend/src/shared/ui/StatusBadge.tsx`, `frontend/src/shared/ui/SeverityBadge.tsx`, `frontend/src/shared/ui/StatCard.tsx`, `frontend/src/shared/ui/JsonSchemaDiffView.tsx`, `frontend/src/shared/ui/EmptyState.tsx`, and `frontend/src/shared/ui/ConfirmDialog.tsx`
  - `Owned Files`: `frontend/src/shared/ui/StatusBadge.tsx`, `frontend/src/shared/ui/SeverityBadge.tsx`, `frontend/src/shared/ui/StatCard.tsx`, `frontend/src/shared/ui/JsonSchemaDiffView.tsx`, `frontend/src/shared/ui/EmptyState.tsx`, `frontend/src/shared/ui/ConfirmDialog.tsx` | `Dependencies`: T003 | `Parallel-Safe`: Yes | `Exact Verification Check`: Each component file is `<= 150 LOC` and `npm run typecheck` exits `0`.

**Checkpoint**: Foundation complete — all shared primitives, migrations, auth, and security guards are verified.

---

## Phase 3: User Story 1 - Register Monitors, 10-Min Keep-Alive & Verified Uptime (Priority: P1) 🎯 MVP

**Goal**: Authenticated monitor CRUD (including 10-Minute Keep-Alive preset & encrypted headers), Virtual-Thread `SKIP LOCKED` probe worker, TLS expiry tracking, and 4-state anti-flapping state machine (`FR-002`–`FR-006`, `FR-014`, `FR-020`).

**Independent Test**: Create a monitor with encrypted headers and a `KEEP_ALIVE_10M` monitor, trigger checks against healthy vs failing endpoints, and confirm single glitches stay `DEGRADED` while 3 consecutive failures transition to `CONFIRMED_DOWN` and recover cleanly.

### Batch US1-A (Parallel Domain Models & Probe Engine — Disjoint Packages)
- [ ] T011 [P] [US1] Create `MonitorEntity`, `MonitorRepository` (including `FOR UPDATE SKIP LOCKED` due-monitor lease query), DTO records, `MonitorService` (enforcing `User.monitorQuota`, SSRF check, AES-GCM encryption, `KEEP_ALIVE_10M` = `600s` preset, Redis 15s summary cache invalidation), and `MonitorController` in `backend/src/main/java/com/pulseguard/monitor/**` citing `data-model.md` (`Monitor.id`, `Monitor.userId`, `Monitor.name`, `Monitor.targetUrl`, `Monitor.httpMethod`, `Monitor.requestBody`, `Monitor.encryptedHeaders`, `Monitor.headerNamesPreview`, `Monitor.presetMode`, `Monitor.intervalSeconds`, `Monitor.degradedLatencyMs`, `Monitor.timeoutMs`, `Monitor.driftDetectionEnabled`, `Monitor.healthState`, `Monitor.consecutiveFailures`, `Monitor.sslDaysRemaining`, `Monitor.paused`, `Monitor.nextCheckAt`, `Monitor.leaseUntil`)
  - `Owned Files`: `backend/src/main/java/com/pulseguard/monitor/**` | `Dependencies`: T006, T007, T008 | `Parallel-Safe`: Yes | `Exact Verification Check`: Verify `MonitorDetailDto` returns `headerNamesPreview` only and never decrypted header values.
- [ ] T012 [P] [US1] Create `CheckResultEntity`, `CheckRollupEntity`, repositories, `SafeHttpProber` (`java.net.http.HttpClient` with `SsrfGuard`, disabled redirects, `1 MB` body stream cap, HTTPS `X509Certificate` expiry days calculation), and `MonitorStateMachine` + unit tests in `backend/src/main/java/com/pulseguard/checker/CheckResultEntity.java`, `backend/src/main/java/com/pulseguard/checker/CheckRollupEntity.java`, `backend/src/main/java/com/pulseguard/checker/CheckResultRepository.java`, `backend/src/main/java/com/pulseguard/checker/CheckRollupRepository.java`, `backend/src/main/java/com/pulseguard/checker/SafeHttpProber.java`, `backend/src/main/java/com/pulseguard/checker/MonitorStateMachine.java`, `backend/src/test/java/com/pulseguard/checker/MonitorStateMachineTest.java`, and `backend/src/test/java/com/pulseguard/checker/SafeHttpProberTest.java` citing `data-model.md` (`CheckResult.id`, `CheckResult.monitorId`, `CheckResult.statusCode`, `CheckResult.latencyMs`, `CheckResult.outcome`, `CheckResult.driftSeverity`, `CheckResult.errorCode`, `CheckResult.checkedAt`, `CheckRollup.bucketHour`, `CheckRollup.totalChecks`, `CheckRollup.successChecks`, `CheckRollup.p95LatencyMs`)
  - `Owned Files`: `backend/src/main/java/com/pulseguard/checker/CheckResult*`, `backend/src/main/java/com/pulseguard/checker/CheckRollup*`, `backend/src/main/java/com/pulseguard/checker/SafeHttpProber.java`, `backend/src/main/java/com/pulseguard/checker/MonitorStateMachine.java`, `backend/src/test/java/com/pulseguard/checker/*Test.java` | `Dependencies`: T006, T007 | `Parallel-Safe`: Yes | `Exact Verification Check`: `.\mvnw.cmd -Dtest=MonitorStateMachineTest,SafeHttpProberTest test` passes all 4 state transitions and `1 MB` truncation test.
- [ ] T013 [P] [US1] Create `IncidentEntity`, `IncidentRepository`, and base `IncidentService` (open/resolve downtime & SSL expiry incidents) in `backend/src/main/java/com/pulseguard/incident/IncidentEntity.java`, `backend/src/main/java/com/pulseguard/incident/IncidentRepository.java`, and `backend/src/main/java/com/pulseguard/incident/IncidentService.java` citing `data-model.md` (`Incident.id`, `Incident.monitorId`, `Incident.userId`, `Incident.kind`, `Incident.severity`, `Incident.status`, `Incident.summary`, `Incident.structuralDiff`, `Incident.candidateSchemaAst`, `Incident.aiExplanation`, `Incident.resolutionNote`)
  - `Owned Files`: `backend/src/main/java/com/pulseguard/incident/IncidentEntity.java`, `backend/src/main/java/com/pulseguard/incident/IncidentRepository.java`, `backend/src/main/java/com/pulseguard/incident/IncidentService.java` | `Dependencies`: T005, T006 | `Parallel-Safe`: Yes | `Exact Verification Check`: `.\mvnw.cmd test-compile` exits `0`.

### Batch US1-B (Sequential Wiring — Lease Worker, Kafka Fan-out & Retention Rollups)
- [ ] T014 [US1] Implement Virtual-Thread `LeaseWorker`, Aiven Kafka producer/consumer wiring for `pulseguard.check.results` and `pulseguard.state.alerts`, `StateMachineConsumer`, `RollupAndRetentionService` (`48h` purge), and `/api/v1/monitors/{id}/check-now` + `/checks` + `/rollups` endpoints in `backend/src/main/java/com/pulseguard/checker/CheckEvents.java`, `backend/src/main/java/com/pulseguard/checker/LeaseWorker.java`, `backend/src/main/java/com/pulseguard/checker/StateMachineConsumer.java`, `backend/src/main/java/com/pulseguard/checker/RollupAndRetentionService.java`, and `backend/src/main/java/com/pulseguard/monitor/MonitorHistoryController.java`
  - `Owned Files`: `backend/src/main/java/com/pulseguard/checker/CheckEvents.java`, `backend/src/main/java/com/pulseguard/checker/LeaseWorker.java`, `backend/src/main/java/com/pulseguard/checker/StateMachineConsumer.java`, `backend/src/main/java/com/pulseguard/checker/RollupAndRetentionService.java`, `backend/src/main/java/com/pulseguard/monitor/MonitorHistoryController.java` | `Dependencies`: T011, T012, T013 | `Parallel-Safe`: No | `Exact Verification Check`: `.\mvnw.cmd test` exits `0`; steady-state green checks execute `0` Redis write calls.

---

## Phase 4: User Story 2 - Zero-Config Silent Failure & Schema Drift Engine (Priority: P1)

**Goal**: Learn value-free JSON structural baselines over `N = 5` `2xx` samples, classify `INFO` / `WARNING` / `BREAKING` drift on `200 OK` responses without false positives on empty arrays/optional fields, and support **Accept New Baseline** (`FR-007`–`FR-009`).

**Independent Test**: Feed 5 healthy JSON samples to `SchemaInferer`, then test missing required key (`BREAKING`), empty array `[]` (`NONE`), new key (`INFO`), non-JSON HTML on `200 OK` (`BREAKING`), and baseline promotion (`version + 1`).

### Batch US2-A (Parallel Pure Drift Engine + Persistence)
- [ ] T015 [P] [US2] Implement value-free Jackson 3 `SchemaAstNode`, multi-sample `SchemaInferer` (`> 50` dynamic-key `MAP` collapse, `ARRAY_UNKNOWN` for `[]`, `presenceRatio`), `SchemaDriftClassifier`, and exhaustive unit tests in `backend/src/main/java/com/pulseguard/drift/SchemaAstNode.java`, `backend/src/main/java/com/pulseguard/drift/SchemaInferer.java`, `backend/src/main/java/com/pulseguard/drift/SchemaDriftClassifier.java`, `backend/src/test/java/com/pulseguard/drift/SchemaInfererTest.java`, and `backend/src/test/java/com/pulseguard/drift/SchemaDriftClassifierTest.java`
  - `Owned Files`: `backend/src/main/java/com/pulseguard/drift/SchemaAstNode.java`, `backend/src/main/java/com/pulseguard/drift/SchemaInferer.java`, `backend/src/main/java/com/pulseguard/drift/SchemaDriftClassifier.java`, `backend/src/test/java/com/pulseguard/drift/*Test.java` | `Dependencies`: T002 | `Parallel-Safe`: Yes | `Exact Verification Check`: `.\mvnw.cmd -Dtest=SchemaInfererTest,SchemaDriftClassifierTest test` passes 100% including zero-PII value assertion and `0` false `BREAKING` alerts on empty arrays/optional fields (`SC-003`).
- [ ] T016 [P] [US2] Create `SchemaBaselineEntity` and `SchemaBaselineRepository` in `backend/src/main/java/com/pulseguard/drift/SchemaBaselineEntity.java` and `backend/src/main/java/com/pulseguard/drift/SchemaBaselineRepository.java` citing `data-model.md` (`SchemaBaseline.id`, `SchemaBaseline.monitorId`, `SchemaBaseline.version`, `SchemaBaseline.sampleCount`, `SchemaBaseline.schemaAst`, `SchemaBaseline.fingerprintSha256`, `SchemaBaseline.active`)
  - `Owned Files`: `backend/src/main/java/com/pulseguard/drift/SchemaBaselineEntity.java`, `backend/src/main/java/com/pulseguard/drift/SchemaBaselineRepository.java` | `Dependencies`: T005 | `Parallel-Safe`: Yes | `Exact Verification Check`: `.\mvnw.cmd test-compile` exits `0`.

### Batch US2-B (Sequential Drift Consumer & Accept-Baseline API)
- [ ] T017 [US2] Implement `DriftConsumer` (consuming `pulseguard.check.results`, updating learning samples `1..5`, opening `SCHEMA_DRIFT` incidents, publishing `pulseguard.drift.events`), `BaselineAcceptService`, and `POST /api/v1/monitors/{id}/baseline/accept` + `IncidentController` in `backend/src/main/java/com/pulseguard/drift/DriftConsumer.java`, `backend/src/main/java/com/pulseguard/drift/BaselineController.java`, and `backend/src/main/java/com/pulseguard/incident/IncidentController.java`
  - `Owned Files`: `backend/src/main/java/com/pulseguard/drift/DriftConsumer.java`, `backend/src/main/java/com/pulseguard/drift/BaselineController.java`, `backend/src/main/java/com/pulseguard/incident/IncidentController.java` | `Dependencies`: T013, T014, T015, T016 | `Parallel-Safe`: No | `Exact Verification Check`: `.\mvnw.cmd test` exits `0` and baseline promotion increments `SchemaBaseline.version` atomically.

---

## Phase 5: User Story 3 - Personal Resend Email/Webhook Alerts & Chaos Simulator (Priority: P2)

**Goal**: Dispatch deduplicated (`15m` Redis cooldown) personal Resend emails (`com.resend:resend-java:4.33.0`) and webhook alerts behind Resilience4j `2.4.0` Circuit Breakers, paired with the built-in controllable Chaos Simulator (`FR-010`–`FR-012`).

**Independent Test**: Trigger `SCHEMA_BREAK_MISSING_FIELD` or `HTTP_500` on `/api/v1/chaos/state`, verify `AlertConsumer` sends 1 alert, suppresses duplicates via Redis `SET NX EX`, and opens Circuit Breaker cleanly if provider errors.

### Batch US3-A (Parallel Alert Module vs Chaos Simulator Module)
- [ ] T018 [P] [US3] Implement `AlertChannelEntity`, `AlertDeliveryEntity`, repositories, Redis `CooldownService`, Resilience4j-guarded `ResendEmailClient` & `WebhookAlertClient`, `AlertConsumer` (consuming `pulseguard.state.alerts` & `pulseguard.drift.events`), `AlertChannelController`, and unit tests in `backend/src/main/java/com/pulseguard/alert/**` and `backend/src/test/java/com/pulseguard/alert/AlertCooldownAndCircuitTest.java` citing `data-model.md` (`AlertChannel.id`, `AlertChannel.userId`, `AlertChannel.channelType`, `AlertChannel.destination`, `AlertChannel.cooldownMinutes`, `AlertChannel.enabled`, `AlertDelivery.deliveryStatus`)
  - `Owned Files`: `backend/src/main/java/com/pulseguard/alert/**`, `backend/src/test/java/com/pulseguard/alert/**` | `Dependencies`: T006, T007, T014, T017 | `Parallel-Safe`: Yes (with T019) | `Exact Verification Check`: `.\mvnw.cmd -Dtest=AlertCooldownAndCircuitTest test` verifies 15m cooldown suppression (`SC-005`) and `CIRCUIT_OPEN` isolation.
- [ ] T019 [P] [US3] Implement built-in `ChaosStateService` and `ChaosController` (`GET/PUT /api/v1/chaos/state`, `GET /api/v1/chaos/target`) in `backend/src/main/java/com/pulseguard/chaos/ChaosStateService.java` and `backend/src/main/java/com/pulseguard/chaos/ChaosController.java` citing `data-model.md` (`ChaosState.mode`)
  - `Owned Files`: `backend/src/main/java/com/pulseguard/chaos/**` | `Dependencies`: T006 | `Parallel-Safe`: Yes (with T018) | `Exact Verification Check`: Verify all 6 `ChaosState.mode` payloads (`HEALTHY_JSON`, `HTTP_500`, `LATENCY_3S`, `SCHEMA_BREAK_MISSING_FIELD`, `SCHEMA_BREAK_TYPE_FLIP`, `NON_JSON_HTML`) respond deterministically.

---

## Phase 6: User Story 4 - Live React Dashboard & Side-Project Scheduler Control (Priority: P2)

**Goal**: Provide the global side-project Scheduler Pause/Resume toggle (`FR-013`) and build the complete React `19.3` + React Router `8.5` + TanStack Query `5.108` + Zustand `5.1` dashboard.

**Independent Test**: Sign in, create a `KEEP_ALIVE_10M` monitor, inspect incidents & structural diffs live, control the Chaos Simulator from the UI, and pause background polling via the top-bar toggle (`SC-007`).

### Batch US4-A (Parallel Backend Scheduler Toggle + 5 Disjoint Frontend Feature Slices)
- [ ] T020 [P] [US4] Implement `SchedulerSettingEntity`, `SchedulerSettingRepository`, `SchedulerControlService` (consulted by `LeaseWorker` before leasing), and `SchedulerController` (`GET/PUT /api/v1/scheduler/status`) in `backend/src/main/java/com/pulseguard/scheduler/**` citing `data-model.md` (`SchedulerSetting.userId`, `SchedulerSetting.schedulerEnabled`, `SchedulerSetting.updatedAt`)
  - `Owned Files`: `backend/src/main/java/com/pulseguard/scheduler/**` | `Dependencies`: T008, T014 | `Parallel-Safe`: Yes | `Exact Verification Check`: When `schedulerEnabled = false`, `LeaseWorker` leases `0` periodic monitors while `/check-now` still works (`SC-007`).
- [ ] T021 [P] [US4] Build frontend Auth views & `ProtectedRoute` + `AppShell` (with live global Scheduler Pause/Resume switch) in `frontend/src/features/auth/LoginPage.tsx`, `frontend/src/features/auth/RegisterPage.tsx`, `frontend/src/features/auth/ProtectedRoute.tsx`, and `frontend/src/shared/ui/AppShell.tsx`
  - `Owned Files`: `frontend/src/features/auth/**`, `frontend/src/shared/ui/AppShell.tsx` | `Dependencies`: T009, T010 | `Parallel-Safe`: Yes | `Exact Verification Check`: All router imports come from `"react-router"`; `npm run typecheck` passes.
- [ ] T022 [P] [US4] Build Monitors feature (`useMonitors.ts` with `15s` TanStack Query polling, `MonitorsPage.tsx`, `MonitorFormModal.tsx` with 1-click **10-Minute Keep-Alive** preset, `MonitorDetailPage.tsx`) in `frontend/src/features/monitors/**`
  - `Owned Files`: `frontend/src/features/monitors/**` | `Dependencies`: T009, T010 | `Parallel-Safe`: Yes | `Exact Verification Check`: Each file `<= 200 LOC` and `npm run typecheck` passes.
- [ ] T023 [P] [US4] Build Incidents & Schema Diff feature (`useIncidents.ts`, `IncidentsPage.tsx`, `IncidentDetailPage.tsx` with `JsonSchemaDiffView`, **Accept New Baseline** button, and resolution note form) in `frontend/src/features/incidents/**`
  - `Owned Files`: `frontend/src/features/incidents/**` | `Dependencies`: T009, T010 | `Parallel-Safe`: Yes | `Exact Verification Check`: `npm run typecheck` passes.
- [ ] T024 [P] [US4] Build Alert Channels & Chaos Simulator UI pages (`useAlertChannels.ts`, `AlertChannelsPage.tsx`, `useChaos.ts`, `ChaosSimulatorPage.tsx`) in `frontend/src/features/alerts/**` and `frontend/src/features/chaos/**`
  - `Owned Files`: `frontend/src/features/alerts/**`, `frontend/src/features/chaos/**` | `Dependencies`: T009, T010 | `Parallel-Safe`: Yes | `Exact Verification Check`: `npm run typecheck` passes.

### Batch US4-B (Sequential Route Assembly)
- [ ] T025 [US4] Wire all routes in `frontend/src/router.tsx` (`createBrowserRouter` from `"react-router"`) and connect `LeaseWorker` to `SchedulerControlService` in `backend/src/main/java/com/pulseguard/checker/LeaseWorker.java`
  - `Owned Files`: `frontend/src/router.tsx`, `backend/src/main/java/com/pulseguard/checker/LeaseWorker.java` | `Dependencies`: T020, T021, T022, T023, T024 | `Parallel-Safe`: No | `Exact Verification Check`: `npm run build` and `.\mvnw.cmd test` both exit `0`.

---

## Phase 7: User Story 5 - Grounded Gemini AI Drift Explainer, Incident Memory & AI Cost Panel (Priority: P3)

**Goal**: Provide optional, graceful-degrading Google Gemini `2.6.0` drift explanations grounded strictly on structural diffs, Hibernate `7.4` `pgvector` (`768d`) past-incident RAG, and token/cost observability (`FR-015`–`FR-018`).

**Independent Test**: Run `GeminiGracefulDegradationTest` both without `GOOGLE_API_KEY` (verifying `AI_DISABLED` graceful behavior and 100% core operation) and with mocked/configured Gemini responses verifying diff-fingerprint caching, `pgvector` retrieval, and `AiUsageLog` cost tracking.

### Batch US5-A (Parallel Backend AI Module vs Frontend AI Observability Slice)
- [ ] T026 [P] [US5] Implement `IncidentMemoryEntity` (`@JdbcTypeCode(SqlTypes.VECTOR)` `@Array(length = 768)`), `AiUsageLogEntity`, repositories, optional `GeminiClientAdapter` (`com.google.genai:google-genai:2.6.0`), `DriftExplainerService` (diff-fingerprint cache + citations), `IncidentMemoryService` (`gemini-embedding-001` cosine search filtered by `userId`), `AiController`, and `GeminiGracefulDegradationTest` in `backend/src/main/java/com/pulseguard/ai/**` and `backend/src/test/java/com/pulseguard/ai/GeminiGracefulDegradationTest.java` citing `data-model.md` (`IncidentMemory.id`, `IncidentMemory.incidentId`, `IncidentMemory.userId`, `IncidentMemory.memoryText`, `IncidentMemory.embedding`, `AiUsageLog.operationType`, `AiUsageLog.modelName`, `AiUsageLog.promptTokens`, `AiUsageLog.completionTokens`, `AiUsageLog.latencyMs`, `AiUsageLog.cacheHit`, `AiUsageLog.estimatedCostUsd`)
  - `Owned Files`: `backend/src/main/java/com/pulseguard/ai/**`, `backend/src/test/java/com/pulseguard/ai/**` | `Dependencies`: T006, T013, T017 | `Parallel-Safe`: Yes (with T027) | `Exact Verification Check`: `.\mvnw.cmd -Dtest=GeminiGracefulDegradationTest test` passes (`SC-008`).
- [ ] T027 [P] [US5] Implement AI Usage & Cost Observability view (`useAiUsage.ts`, `AiObservabilityPage.tsx`) in `frontend/src/features/ai-usage/**`
  - `Owned Files`: `frontend/src/features/ai-usage/**` | `Dependencies`: T009, T010 | `Parallel-Safe`: Yes (with T026) | `Exact Verification Check`: `npm run typecheck` passes.

### Batch US5-B (Sequential AI Hook Integration)
- [ ] T028 [US5] Connect `IncidentController` resolve/detail flows to `IncidentMemoryService` & `DriftExplainerService` and register `/ai-usage` route in `backend/src/main/java/com/pulseguard/incident/IncidentController.java`, `frontend/src/features/incidents/IncidentDetailPage.tsx`, and `frontend/src/router.tsx`
  - `Owned Files`: `backend/src/main/java/com/pulseguard/incident/IncidentController.java`, `frontend/src/features/incidents/IncidentDetailPage.tsx`, `frontend/src/router.tsx` | `Dependencies`: T025, T026, T027 | `Parallel-Safe`: No | `Exact Verification Check`: `.\mvnw.cmd test` and `npm run build` both exit `0`.

---

## Phase 8: Polish & Cross-Cutting Verification

**Purpose**: Final LOC budget audit, OTLP cardinality verification, container packaging (`D:\DockerData` safe), and quickstart walkthrough verification.

- [ ] T029 Add multi-stage slim `Dockerfile` (`eclipse-temurin:21-jre-alpine`) and project `README.md` (documenting architecture, `D:` storage protection, and Chaos demo script) in `D:\codes\PulseGuard\backend\Dockerfile` and `D:\codes\PulseGuard\README.md`
  - `Owned Files`: `backend/Dockerfile`, `README.md` | `Dependencies`: T028 | `Parallel-Safe`: No | `Exact Verification Check`: Audit confirms every `.java`, `.ts`, and `.tsx` file is `<= 250 LOC`, `.\mvnw.cmd test` passes, and `npm run build` succeeds with `0` warnings/errors.

---

## Dependencies & Execution Order

- **Phase 1 (Setup)** -> **Phase 2 (Foundational)** -> Unlocks User Stories:
  - **US1 (P1 - Core Uptime & Keep-Alive)** -> **US2 (P1 - Silent Failure Schema Drift)** -> **US3 (P2 - Personal Resend Alerts & Chaos Simulator)** -> **US4 (P2 - React Dashboard & Pause Control)** -> **US5 (P3 - Optional Grounded Gemini AI & RAG)** -> **Phase 8 (Polish)**.
- Note: Frontend feature slices (`T021`–`T024`, `T027`) depend only on Phase 2 (`T009`, `T010`) and `contracts/rest-and-events.md`, so `/swarm` workers can build frontend slices concurrently with backend phases `US1`–`US3`!

## Parallel Execution Examples (`/swarm` + `/boost`)

```text
# Parallel Batch F2 (5 workers, 0 overlapping files):
Worker 1 -> T006 (common/GlobalExceptionHandler, TelemetryMeters)
Worker 2 -> T007 (common/AesGcmCryptoService, SsrfGuard + unit tests)
Worker 3 -> T008 (auth/** Nimbus JWT + refresh rotation)
Worker 4 -> T009 (frontend/src/shared/api + store)
Worker 5 -> T010 (frontend/src/shared/ui reusable primitives)

# Parallel Batch US4-A (5 workers, 0 overlapping files):
Worker 1 -> T020 (backend scheduler/**)
Worker 2 -> T021 (frontend auth/** + AppShell)
Worker 3 -> T022 (frontend monitors/**)
Worker 4 -> T023 (frontend incidents/**)
Worker 5 -> T024 (frontend alerts/** + chaos/**)
```

## Implementation Strategy

1. **MVP First (`Phase 1` + `Phase 2` + `US1` + `US2`)**: Delivers authenticated monitors, 10-Minute Keep-Alive, SSRF-guarded Virtual-Thread checks, and deterministic `200 OK` Silent Failure detection.
2. **Operational & Demo Ready (`+ US3` + `US4`)**: Adds personal Resend email alerts, Chaos Simulator, live React dashboard, and side-project Scheduler Pause toggle.
3. **AI & RAG Layer (`+ US5` + `Phase 8`)**: Adds grounded Gemini drift explanations, `pgvector` past-incident memory, and AI token/cost observability.
