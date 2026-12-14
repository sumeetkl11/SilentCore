# Graph Report - PulseGuard  (2026-12-14)

## Corpus Check
- 165 files · ~76,924 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 8 file(s) not represented in the graph (top: (none) 4, .cmd 2, .example 1)

## Summary
- 1885 nodes · 5569 edges · 126 communities (68 shown, 58 thin omitted)
- Extraction: 89% EXTRACTED · 11% INFERRED · 0% AMBIGUOUS · INFERRED: 632 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Community Hubs (Navigation)
- Spring Security & Nimbus JWT
- Global ProblemDetail Exception Handling
- Backend Repositories & Test Assertions
- Alert & AI Persistence Repositories
- Cooldown & Lease Worker Scheduling
- SpecKit Agent Workflow Config
- Alert Consumer & Dispatching
- Frontend Core React Dependencies
- Monitor Entity & DTO Mapping
- Auth Login & Token Issuance
- Monitor Controller & Detail DTOs
- REST Controllers & Auth Principals
- Schema AST Node Kinds
- PowerShell SpecKit Helper Scripts
- Check Results & Outcome Enums
- JPA Database Entities
- Drift Consumer & Cache Eviction
- Frontend Build & Tailwind Tooling
- Monitor Detail & Form UI
- Schema Drift Classification
- AI & Channel Controller Endpoints
- Incident Memory Cosine Similarity
- Chaos Simulator Controller
- Monitor Health State Machine
- Gemini Client & Chaos State
- SSRF Guard & DNS Resolution
- Schema AST Factory Methods
- Markdown Section Extraction Utility
- Incident List & Detail UI
- Frontend Shared TypeScript Types
- Incident Summary & Kind Enums
- Gemini Embedding & Generation
- Safe HTTP Prober Execution
- Drift Explainer Service
- Incident Memory JPA Entity
- Alert Delivery Status Tracking
- Lease Worker Batch Polling
- Alert Channels UI & Hooks
- Frontend TypeScript Config
- Future Plans & Data Model Docs
- AI Usage Log Tracking
- User Registration & Channel Tests
- SafeHttpProber Security Tests
- State Machine Kafka Consumer
- OTLP Observability Config
- Baseline Acceptance & Incidents
- Auth Refresh Token Rotation Tests
- Global Scheduler Toggle Controller
- Kafka Consumer YAML Config
- Docker Compose Services
- AI Observability Dashboard UI
- Alert Channel Entity & Lookup
- Check Result & Rollup Queries
- Gemini & Security Config Keys
- Resend Email & Cooldown Tests
- Schema Drift Classifier Tests
- Incident Severity Classification
- TanStack Query Key Factory
- PostgreSQL pgvector JDBC Type
- Alert Channel Validation & Types
- Auth Service & Refresh Sessions
- Drift Consumer & Baseline Tests
- JPA & Flyway YAML Config
- Monitor Service Caching Tests
- Incident Memory Postgres Detection
- Check Rollup Hourly Entity
- Common Security & Exception Tests
- Architecture & Anti-Flapping Docs
- Typed Frontend API Client
- AI Usage DTOs & Explainer
- Auth & Alert Request DTOs
- Resilience4j Circuit Breaker Config
- Test Environment Secrets Config
- Test Kafka SASL Config
- Chaos Simulator Frontend UI
- State Alert Event Publishing
- SSRF Guard Validation Tests
- HikariCP Datasource Pool Config
- Test Observability & Redis Config
- Security & Pipeline Architecture Docs
- Similar Incidents Detail Loading
- Test JPA & Hibernate Config
- Project Planning & Spec Checklists
- Bounded-Cardinality Telemetry Meters
- Spring Boot Application Entrypoint
- Monitor History Pagination API
- Production Redis YAML Config
- User Rate Limiter Tests
- Test Redis YAML Config
- Test Datasource YAML Config
- Actuator Endpoints YAML Config
- JWT TTL & Secret Config
- Test OTLP Metrics Config
- ADR-01 Tech Stack Lock
- ADR-05 Alerting & Redis Cooldown
- ADR-06 Gemini RAG & pgvector
- Frontend Auth & Exception Contracts
- Kafka Event Topic Contracts
- REST API & Chaos State Docs
- Grafana Cloud OTLP Docs
- Value-Free JSON Diff UI Docs
- Query Keys Factory Docs
- Telemetry Meters Architecture Docs
- Frontend HTML Entry Point
- Maven Backend Project POM
- SpecKit Checklist Template
- SpecKit Plan Template
- SpecKit Spec Template
- SpecKit Tasks Template
- AI Usage Log Data Model
- Chaos Simulator Specification
- AI Drift Explainer Spec
- Global Scheduler Control Spec

## God Nodes (most connected - your core abstractions)
1. `MonitorEntity` - 77 edges
2. `IncidentEntity` - 60 edges
3. `SchemaAstNode` - 44 edges
4. `MonitorRepository` - 42 edges
5. `PulseGuardException` - 37 edges
6. `apiRequest()` - 36 edges
7. `SchemaInferer` - 33 edges
8. `LeaseWorker` - 31 edges
9. `SsrfGuard` - 31 edges
10. `AlertCooldownAndCircuitTest` - 31 edges

## Surprising Connections (you probably didn't know these)
- `Principle V: Cloud Free-Tier Quota & D-Drive Storage Hygiene` --semantically_similar_to--> `ADR-02: Storage-Safe Hybrid Cloud & D-Drive Redirection`  [INFERRED] [semantically similar]
  .specify/memory/constitution.md → docs/01-research-verification.md
- `Principle IV: SSRF Defense, Encryption & Value-Free Inspection` --conceptually_related_to--> `AesGcmCryptoService (AES-256-GCM)`  [INFERRED]
  .specify/memory/constitution.md → docs/02-architecture-and-contracts.md
- `Principle IV: SSRF Defense, Encryption & Value-Free Inspection` --conceptually_related_to--> `SsrfGuard (DNS-Resolving SSRF Protection)`  [INFERRED]
  .specify/memory/constitution.md → docs/02-architecture-and-contracts.md
- `Collaborative Team Workspaces & Activity Feed` --references--> `AlertChannel Entity`  [INFERRED]
  future_plans.md → specs/001-silent-failure-monitor/data-model.md
- `Branded Resend HTML Email Alerts` --conceptually_related_to--> `AlertDelivery Entity`  [INFERRED]
  future_plans.md → specs/001-silent-failure-monitor/data-model.md

## Import Cycles
- None detected.

## Hyperedges (group relationships)
- **PulseGuard Cloud Free-Tier Data & Ops Plane** — docs_01_research_verification_neon_pgvector, docs_01_research_verification_upstash_redis, docs_01_research_verification_aiven_kafka, docs_01_research_verification_resend_alerts, docs_01_research_verification_gemini_rag, docs_01_research_verification_grafana_otlp [EXTRACTED 1.00]
- **Silent Failure & Schema Drift Detection Pipeline** — docs_02_architecture_and_contracts_lease_worker, docs_02_architecture_and_contracts_safe_http_prober, docs_02_architecture_and_contracts_ssrf_guard, docs_02_architecture_and_contracts_schema_inferer_classifier, docs_01_research_verification_aiven_kafka [EXTRACTED 1.00]
- **GitHub Spec Kit Planning Templates** — specify_templates_checklist_template_doc, specify_templates_constitution_template_doc, specify_templates_plan_template_doc, specify_templates_spec_template_doc, specify_templates_tasks_template_doc [INFERRED 0.95]
- **PulseGuard 3-Topic Kafka Event Pipeline** — specs_001_silent_failure_monitor_contracts_rest_and_events_kafka_check_results, specs_001_silent_failure_monitor_contracts_rest_and_events_kafka_state_alerts, specs_001_silent_failure_monitor_contracts_rest_and_events_kafka_drift_events [EXTRACTED 1.00]
- **PulseGuard Core Monitoring & Drift Data Model** — specs_001_silent_failure_monitor_data_model_monitor, specs_001_silent_failure_monitor_data_model_check_result, specs_001_silent_failure_monitor_data_model_schema_baseline, specs_001_silent_failure_monitor_data_model_incident [EXTRACTED 1.00]
- **PulseGuard Locked Architecture Decisions** — specs_001_silent_failure_monitor_research_spring_boot_4_2, specs_001_silent_failure_monitor_research_nimbus_jwt_auth, specs_001_silent_failure_monitor_research_cloud_free_tier_plane, specs_001_silent_failure_monitor_research_gemini_pgvector_rag, specs_001_silent_failure_monitor_research_react_19_spa_stack [EXTRACTED 1.00]

## Communities (126 total, 58 thin omitted)

### Community 0 - "Spring Security & Nimbus JWT"
Cohesion: 0.05
Nodes (4): NimbusSecurityConfig, AesGcmCryptoService, MutationRateLimitFilter, AesGcmCryptoServiceTest

### Community 1 - "Global ProblemDetail Exception Handling"
Cohesion: 0.10
Nodes (11): GlobalExceptionHandler, ErrorCode, AI_DISABLED, CONFLICT, INVALID_CREDENTIALS, NOT_FOUND, QUOTA_EXCEEDED, RATE_LIMITED (+3 more)

### Community 2 - "Backend Repositories & Test Assertions"
Cohesion: 0.14
Nodes (4): UserRepository, GeminiGracefulDegradationTest, MonitorDetailPayloadTest, SchedulerControlTest

### Community 3 - "Alert & AI Persistence Repositories"
Cohesion: 0.14
Nodes (4): CheckEvents, CheckRollupDto, SchemaBaselineDto, CreateMonitorRequest

### Community 4 - "Cooldown & Lease Worker Scheduling"
Cohesion: 0.17
Nodes (9): CooldownService, LeaseWorker, DriftCheckProbe, SchedulerPauseProbe, StateMachineConsumer, UserRateLimiter, DriftConsumer, MonitorRepository (+1 more)

### Community 5 - "SpecKit Agent Workflow Config"
Cohesion: 0.05
Nodes (37): args, inputs, integration, spec, speckit_review_plan_verdict, speckit_review_spec_verdict, default, prompt (+29 more)

### Community 6 - "Alert Consumer & Dispatching"
Cohesion: 0.12
Nodes (5): AlertConsumer, AlertPayload, DispatchResult, ResendEmailClient, WebhookAlertClient

### Community 7 - "Frontend Core React Dependencies"
Cohesion: 0.12
Nodes (27): dependencies, lucide-react@1.90.0, react@19.3.1, react-dom@19.3.1, react-router@8.5.4, @tanstack/react-query@5.108.7, zustand@5.1.0, LocationState (+19 more)

### Community 10 - "Auth Login & Token Issuance"
Cohesion: 0.11
Nodes (3): LoginRequest, RefreshSessionEntity, UserEntity

### Community 11 - "Monitor Controller & Detail DTOs"
Cohesion: 0.13
Nodes (11): MonitorDtos, MonitorDetailDto, MonitorSummaryDto, UpdateMonitorRequest, HttpMethod, GET, POST, PresetMode (+3 more)

### Community 12 - "REST Controllers & Auth Principals"
Cohesion: 0.22
Nodes (5): AiController, AuthController, LogoutRequest, SecurityActor, BaselineController

### Community 13 - "Schema AST Node Kinds"
Cohesion: 0.09
Nodes (13): NodeKind, ARRAY, ARRAY_UNKNOWN, MAP, OBJECT, PRIMITIVE, PrimitiveType, BOOLEAN (+5 more)

### Community 14 - "PowerShell SpecKit Helper Scripts"
Cohesion: 0.15
Nodes (20): ConvertTo-AsciiJson(), Find-SpecifyRoot(), Format-SpecKitCommand(), Get-CurrentBranch(), Get-FeaturePathsEnv(), Get-InvokeSeparator(), Get-NormalizedPriority(), Get-Python3Command() (+12 more)

### Community 15 - "Check Results & Outcome Enums"
Cohesion: 0.10
Nodes (15): CheckResultEntity, CheckOutcome, BODY_TOO_LARGE, DEGRADED_LATENCY, HTTP_ERROR, NETWORK_ERROR, SSRF_BLOCKED, SUCCESS (+7 more)

### Community 17 - "Drift Consumer & Cache Eviction"
Cohesion: 0.15
Nodes (3): DriftEvent, SchemaBaselineEntity, SchemaBaselineRepository

### Community 18 - "Frontend Build & Tailwind Tooling"
Cohesion: 0.10
Nodes (26): zod@4.6.7, devDependencies, tailwindcss@4.3.5, @tailwindcss/vite@4.3.5, @types/react@19.3.3, @types/react-dom@19.3.0, typescript@7.0.2, vite@8.4.2 (+18 more)

### Community 19 - "Monitor Detail & Form UI"
Cohesion: 0.21
Nodes (23): MonitorDetailPage(), HeaderPair, MonitorFormModal(), MonitorFormModalProps, HEALTH_STATES, MonitorsPage(), buildMonitorQuery(), formatInterval() (+15 more)

### Community 20 - "Schema Drift Classification"
Cohesion: 0.18
Nodes (10): SchemaDriftClassifier, DriftClassification, DriftSeverity, BREAKING, INFO, LEARNING, NONE, WARNING (+2 more)

### Community 21 - "AI & Channel Controller Endpoints"
Cohesion: 0.19
Nodes (4): UserDto, ResolveIncidentRequest, MonitorController, MonitorHistoryController

### Community 23 - "Chaos Simulator Controller"
Cohesion: 0.15
Nodes (13): ChaosController, ChaosStateResponse, UpdateChaosStateRequest, UpdateChaosStateResponse, ChaosStateService, ChaosMode, HEALTHY_JSON, HTTP_500 (+5 more)

### Community 24 - "Monitor Health State Machine"
Cohesion: 0.20
Nodes (11): MonitorStateMachine, HealthState, CONFIRMED_DOWN, DEGRADED, PAUSED, PENDING, RECOVERED, UP (+3 more)

### Community 26 - "SSRF Guard & DNS Resolution"
Cohesion: 0.16
Nodes (3): SsrfGuard, DnsResolver, ResolvedTarget

### Community 29 - "Markdown Section Extraction Utility"
Cohesion: 0.13
Nodes (8): _anchor(), _link_labels(), _main(), replace_section(), SectionCandidate, SectionDiagnostic, SectionReplacementError, validate_section_selector()

### Community 30 - "Incident List & Detail UI"
Cohesion: 0.18
Nodes (20): formatDate(), IncidentDetailPage(), formatTime(), IncidentsPage(), KIND_LABELS, KIND_OPTIONS, STATUS_BADGE, STATUS_OPTIONS (+12 more)

### Community 31 - "Frontend Shared TypeScript Types"
Cohesion: 0.11
Nodes (20): AlertDeliveryDto, AlertDeliveryStatus, CheckExecutionDto, CheckOutcome, CheckResultDto, CheckRollupDto, DriftSeverity, IncidentDetailDto (+12 more)

### Community 32 - "Incident Summary & Kind Enums"
Cohesion: 0.22
Nodes (11): IncidentSummaryDto, IncidentEntity, IncidentKind, DOWNTIME, SCHEMA_DRIFT, SSL_EXPIRY, IncidentStatus, ACKNOWLEDGED (+3 more)

### Community 34 - "Safe HTTP Prober Execution"
Cohesion: 0.20
Nodes (3): SafeHttpProber, ProbeOutcome, ProbeRequest

### Community 36 - "Incident Memory JPA Entity"
Cohesion: 0.13
Nodes (3): IncidentMemoryEntity, IncidentMemoryRepository, SimilarMemoryProjection

### Community 37 - "Alert Delivery Status Tracking"
Cohesion: 0.14
Nodes (9): AlertDeliveryEntity, DeliveryStatus, CIRCUIT_OPEN, FAILED, SENT, SUPPRESSED_COOLDOWN, AlertDeliveryRepository, IncidentController (+1 more)

### Community 39 - "Alert Channels UI & Hooks"
Cohesion: 0.21
Nodes (16): AlertChannelsPage(), validateDestination(), CreateAlertChannelInput, errorMessage(), TestAlertChannelResult, useAlertChannels(), useCreateAlertChannel(), useDeleteAlertChannel() (+8 more)

### Community 40 - "Frontend TypeScript Config"
Cohesion: 0.10
Nodes (19): compilerOptions, allowImportingTsExtensions, isolatedModules, jsx, lib, module, moduleDetection, moduleResolution (+11 more)

### Community 41 - "Future Plans & Data Model Docs"
Cohesion: 0.10
Nodes (16): Branded Resend HTML Email Alerts, Collaborative Team Workspaces & Activity Feed, Composite Project Groups (V4), Multi-Endpoint Keep-Alive Stack Mode, AlertChannel Entity, AlertDelivery Entity, CheckResult Entity, CheckRollup Entity (+8 more)

### Community 42 - "AI Usage Log Tracking"
Cohesion: 0.18
Nodes (5): AiUsageLogEntity, OperationType, DRIFT_EXPLAIN, INCIDENT_EMBED, SIMILARITY_QUERY

### Community 45 - "State Machine Kafka Consumer"
Cohesion: 0.14
Nodes (7): HealthState, CONFIRMED_DOWN, DEGRADED, PAUSED, PENDING, RECOVERED, UP

### Community 46 - "OTLP Observability Config"
Cohesion: 0.12
Nodes (18): enabled, headers, otlp, url, Authorization, export, management, logging (+10 more)

### Community 47 - "Baseline Acceptance & Incidents"
Cohesion: 0.29
Nodes (3): PulseGuardException, AcceptBaselineRequest, IncidentService

### Community 49 - "Global Scheduler Toggle Controller"
Cohesion: 0.17
Nodes (6): SchedulerController, UpdateSchedulerStatusRequest, SchedulerControlService, SchedulerStatusResponse, SchedulerUpdateResponse, SchedulerSettingRepository

### Community 50 - "Kafka Consumer YAML Config"
Cohesion: 0.12
Nodes (17): auto-offset-reset, group-id, key-deserializer, value-deserializer, bootstrap-servers, consumer, producer, properties (+9 more)

### Community 51 - "Docker Compose Services"
Cohesion: 0.12
Nodes (16): build, env_file, ports, profiles, volumes, context, dockerfile, image (+8 more)

### Community 52 - "AI Observability Dashboard UI"
Cohesion: 0.17
Nodes (14): AiObservabilityPage(), formatDate(), formatRate(), formatUsd(), OPERATION_LABELS, WINDOW_OPTIONS, useAiUsage(), queryKeys (+6 more)

### Community 55 - "Check Result & Rollup Queries"
Cohesion: 0.20
Nodes (3): CheckResultRepository, CheckRollupRepository, RollupAndRetentionService

### Community 56 - "Gemini & Security Config Keys"
Cohesion: 0.13
Nodes (15): api-key, embedding-dimensions, embedding-model, model, allowed-origin, headers-aes-key-base64, pulseguard, ai (+7 more)

### Community 59 - "Incident Severity Classification"
Cohesion: 0.18
Nodes (6): IncidentSeverity, BREAKING, CRITICAL, INFO, WARNING, JsonNodeConverter

### Community 60 - "TanStack Query Key Factory"
Cohesion: 0.23
Nodes (11): IncidentFilters, MonitorFilters, HealthState, IncidentKind, IncidentStatus, PresetMode, ToastNotice, UiState (+3 more)

### Community 62 - "Alert Channel Validation & Types"
Cohesion: 0.23
Nodes (8): AlertChannelController, ChannelType, RESEND_EMAIL, WEBHOOK, AlertDtos, AlertChannelDto, CreateAlertChannelRequest, TestAlertResponse

### Community 65 - "JPA & Flyway YAML Config"
Cohesion: 0.15
Nodes (13): name, enabled, locations, ddl-auto, hibernate, open-in-view, spring, application (+5 more)

### Community 69 - "Common Security & Exception Tests"
Cohesion: 0.20
Nodes (3): CommonPrimitivesTest, TestAdviceController, ValidationPayload

### Community 70 - "Architecture & Anti-Flapping Docs"
Cohesion: 0.21
Nodes (10): Research, Live Verification & Architecture Lock, AppShell.tsx (Layout & Scheduler Toggle), Technical Architecture, Shared Catalog & Contracts, Anti-Flapping 4-State Lifecycle, Chaos Target Simulator (/api/v1/chaos/*), 10-Minute Keep-Alive Preset (KEEP_ALIVE_10M), PulseGuard Platform, Background Scheduler Pause/Resume Toggle (+2 more)

### Community 71 - "Typed Frontend API Client"
Cohesion: 0.29
Nodes (10): ApiError, apiRequest(), ApiRequestOptions, AUTH_SKIP_REFRESH_PATHS, parseError(), performRefresh(), refreshAccessTokenOnce(), sendFetch() (+2 more)

### Community 72 - "AI Usage DTOs & Explainer"
Cohesion: 0.22
Nodes (3): AiDtos, AiUsageLogDto, AiUsageSummaryDto

### Community 73 - "Auth & Alert Request DTOs"
Cohesion: 0.22
Nodes (3): AuthDtos, RefreshRequest, RefreshResponseDto

### Community 74 - "Resilience4j Circuit Breaker Config"
Cohesion: 0.18
Nodes (11): instances, resendAlert, webhookAlert, failure-rate-threshold, sliding-window-size, wait-duration-in-open-state, resilience4j, circuitbreaker (+3 more)

### Community 75 - "Test Environment Secrets Config"
Cohesion: 0.18
Nodes (11): api-key, headers-aes-key-base64, access-ttl-seconds, refresh-ttl-days, secret, pulseguard, ai, crypto (+3 more)

### Community 76 - "Test Kafka SASL Config"
Cohesion: 0.18
Nodes (11): bootstrap-servers, listener, properties, ssl, auto-startup, [sasl.jaas.config], [sasl.mechanism], [security.protocol] (+3 more)

### Community 77 - "Chaos Simulator Frontend UI"
Cohesion: 0.36
Nodes (9): CHAOS_MODES, ChaosModeOption, ChaosSimulatorPage(), UpdateChaosResponse, useChaosState(), useUpdateChaosMode(), ChaosMode, ChaosStateDto (+1 more)

### Community 81 - "HikariCP Datasource Pool Config"
Cohesion: 0.20
Nodes (10): hikari, password, url, username, idle-timeout, keepalive-time, max-lifetime, maximum-pool-size (+2 more)

### Community 82 - "Test Observability & Redis Config"
Cohesion: 0.22
Nodes (10): otlp, redis, export, management, health, logging, tracing, enabled (+2 more)

### Community 83 - "Security & Pipeline Architecture Docs"
Cohesion: 0.28
Nodes (7): Aiven Free Apache Kafka (SASL_SSL, 3 Topics), AesGcmCryptoService (AES-256-GCM), Pauseable Check Lease Worker (SKIP LOCKED), SafeHttpProber (SsrfGuard + TLS Expiry + 1MB Cap), SchemaInferer & DriftClassifier (Jackson 3 AST), SsrfGuard (DNS-Resolving SSRF Protection), PulseGuard Architecture & Quality Review (Eval Report)

### Community 85 - "Test JPA & Hibernate Config"
Cohesion: 0.25
Nodes (7): enabled, ddl-auto, hibernate, open-in-view, spring, flyway, jpa

### Community 86 - "Project Planning & Spec Checklists"
Cohesion: 0.29
Nodes (6): Architecture, Security & Quota Checklist, Specification Quality Checklist, PulseGuard Implementation Plan, End-to-End Acceptance Validation Scenarios, PulseGuard Platform Specification, Swarm-Safe Parallel Task Graph (T001-T029)

### Community 90 - "Production Redis YAML Config"
Cohesion: 0.33
Nodes (6): redis, repositories, timeout, url, enabled, data

### Community 92 - "Test Redis YAML Config"
Cohesion: 0.40
Nodes (5): redis, repositories, url, enabled, data

### Community 93 - "Test Datasource YAML Config"
Cohesion: 0.40
Nodes (5): driver-class-name, password, url, username, datasource

### Community 94 - "Actuator Endpoints YAML Config"
Cohesion: 0.50
Nodes (4): web, include, endpoints, exposure

### Community 95 - "JWT TTL & Secret Config"
Cohesion: 0.50
Nodes (4): access-ttl-seconds, refresh-ttl-days, secret, jwt

### Community 96 - "Test OTLP Metrics Config"
Cohesion: 0.50
Nodes (4): enabled, otlp, export, metrics

### Community 100 - "Frontend Auth & Exception Contracts"
Cohesion: 0.67
Nodes (3): apiClient.ts (Typed Fetch + Single-Flight Refresh), authStore.ts (Zustand 5.1.0 Auth Store), GlobalExceptionHandler (RFC 7807 ProblemDetail)

### Community 101 - "Kafka Event Topic Contracts"
Cohesion: 0.67
Nodes (3): Kafka Topic: pulseguard.check.results, Kafka Topic: pulseguard.drift.events, Kafka Topic: pulseguard.state.alerts

## Knowledge Gaps
- **118 isolated node(s):** `com.pulseguard:pulseguard-backend`, `DRIFT_EXPLAIN`, `INCIDENT_EMBED`, `SIMILARITY_QUERY`, `RESEND_EMAIL` (+113 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 499 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **58 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `MonitorEntity` connect `Monitor Entity & DTO Mapping` to `Drift Consumer & Baseline Tests`, `Backend Repositories & Test Assertions`, `Cooldown & Lease Worker Scheduling`, `Lease Worker Batch Polling`, `AI Usage DTOs & Explainer`, `Test Mocks & Auth Payloads`, `Auth Login & Token Issuance`, `Monitor Controller & Detail DTOs`, `REST Controllers & Auth Principals`, `State Machine Kafka Consumer`, `State Alert Event Publishing`, `JPA Database Entities`, `Drift Consumer & Cache Eviction`, `Similar Incidents Detail Loading`?**
  _High betweenness centrality (0.035) - this node is a cross-community bridge._
- **What connects `com.pulseguard:pulseguard-backend`, `DRIFT_EXPLAIN`, `INCIDENT_EMBED` to the rest of the system?**
  _118 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `Spring Security & Nimbus JWT` be split into smaller, more focused modules?**
  _Cohesion score 0.053005464480874315 - nodes in this community are weakly interconnected._
- **Why does `IncidentEntity` connect `Incident Summary & Kind Enums` to `Gemini Embedding & Generation`, `Backend Repositories & Test Assertions`, `Incident Memory Postgres Detection`, `Drift Explainer Service`, `Cooldown & Lease Worker Scheduling`, `AI Usage DTOs & Explainer`, `Test Mocks & Auth Payloads`, `REST Controllers & Auth Principals`, `Baseline Acceptance & Incidents`, `JPA Database Entities`, `Similar Incidents Detail Loading`, `Incident Memory Cosine Similarity`, `Incident Severity Classification`?**
  _High betweenness centrality (0.031) - this node is a cross-community bridge._
- **Should `Global ProblemDetail Exception Handling` be split into smaller, more focused modules?**
  _Cohesion score 0.1026827012025902 - nodes in this community are weakly interconnected._
- **Why does `SsrfGuard` connect `SSRF Guard & DNS Resolution` to `Safe HTTP Prober Execution`, `Alert & AI Persistence Repositories`, `Cooldown & Lease Worker Scheduling`, `Alert Consumer & Dispatching`, `Monitor Controller & Detail DTOs`, `REST Controllers & Auth Principals`, `SafeHttpProber Security Tests`, `SSRF Guard Validation Tests`, `Alert Channel Entity & Lookup`, `Gemini Client & Chaos State`, `Prober & Crypto Unit Tests`, `Alert Channel Validation & Types`?**
  _High betweenness centrality (0.020) - this node is a cross-community bridge._
- **Should `Backend Repositories & Test Assertions` be split into smaller, more focused modules?**
  _Cohesion score 0.14102564102564102 - nodes in this community are weakly interconnected._