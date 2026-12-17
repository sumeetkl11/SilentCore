# Graph Report - PulseGuard  (2026-12-17)

## Corpus Check
- 297 files · ~136,573 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 11 file(s) not represented in the graph (top: (none) 6, .cmd 2, .example 1)

## Summary
- 3302 nodes · 10832 edges · 164 communities (108 shown, 56 thin omitted)
- Extraction: 88% EXTRACTED · 12% INFERRED · 0% AMBIGUOUS · INFERRED: 1254 edges (avg confidence: 0.86)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `5169dc54`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- NimbusSecurityConfig.java
- Global ProblemDetail Exception Handling
- AiAssistantIsolationTest.java
- tools.jackson.databind.json.JsonMapper
- SpecKit Agent Workflow Config
- Alert Consumer & Dispatching
- react
- Monitor Entity & DTO Mapping
- RefreshSessionEntity
- MonitorService
- IncidentController.java
- NodeKind
- PowerShell SpecKit Helper Scripts
- Check Results & Outcome Enums
- JPA Database Entities
- Drift Consumer & Cache Eviction
- Frontend Build & Tailwind Tooling
- MonitorDetailPage.tsx
- Schema Drift Classification
- org.springframework.security.oauth2.jwt.Jwt
- Incident Memory Cosine Similarity
- Chaos Simulator Controller
- Monitor Health State Machine
- SSRF Guard & DNS Resolution
- Prober & Crypto Unit Tests
- Schema AST Factory Methods
- Markdown Section Extraction Utility
- apiRequest
- types.ts
- IncidentEntity
- GeminiClientAdapter
- Safe HTTP Prober Execution
- Drift Explainer Service
- GeminiGracefulDegradationTest
- Alert Delivery Status Tracking
- Alert Channels UI & Hooks
- Frontend TypeScript Config
- router.tsx
- AI Usage Log Tracking
- User Registration & Channel Tests
- SafeHttpProber Security Tests
- HealthState
- OTLP Observability Config
- PulseGuardException
- org.junit.jupiter.api.Test
- WorkspaceAccessService
- Kafka Consumer YAML Config
- Docker Compose Services
- MonitorsPage.tsx
- org.springframework.transaction.annotation.Transactional
- AlertChannelEntity
- ActionType
- pulseguard
- .acceptInvite
- Schema Drift Classifier Tests
- lucide-react
- backend
- DeployCanaryService
- Alert Channel Validation & Types
- UserRepository
- JPA & Flyway YAML Config
- UserEntity
- Check Rollup Hourly Entity
- Common Security & Exception Tests
- Architecture & Anti-Flapping Docs
- Provider
- org.springframework.stereotype.Service
- .from
- Resilience4j Circuit Breaker Config
- Test Environment Secrets Config
- Test Kafka SASL Config
- org.springframework.stereotype.Component
- .processCheckEvent
- SSRF Guard Validation Tests
- HikariCP Datasource Pool Config
- Test Observability & Redis Config
- IncidentController
- Test JPA & Hibernate Config
- AiAssistantService
- Bounded-Cardinality Telemetry Meters
- Spring Boot Application Entrypoint
- pulseguard-illustrated-guide.md
- Production Redis YAML Config
- User Rate Limiter Tests
- Test Redis YAML Config
- Test Datasource YAML Config
- LlmModelCatalogService
- Test OTLP Metrics Config
- EmailTemplateRenderer
- Tasks: PulseGuard — Silent Failure Detection & Keep-Alive Uptime Monitor
- DashboardTelemetryPanel.tsx
- MonitorFormModal.tsx
- AuthActionTokenEntity
- ServerLlmFallbackChain
- UserApiKeyService
- SettingsPage.tsx
- README.md
- PulseGuard v2 — Execution Orchestration Prompt (LOCKED)
- Frontend HTML Entry Point
- Maven Backend Project POM
- SpecKit Checklist Template
- SpecKit Plan Template
- SpecKit Spec Template
- SpecKit Tasks Template
- OAuth2SecurityConfig.java
- .rejectsBatchExceedingQuotaWithZeroNewInsertsAndSerializesConcurrentBatches
- Neon PostgreSQL Operations, `-pooler` Split & Recovery Runbook
- 2. Canonical Entities & Constrained Fields
- User Scenarios & Testing *(mandatory)*
- DnsRebindingProtectionTest.java
- PinnedHttpClientFactory
- PulseGuard: Honest Project Review, Verification & Improved Plan
- services
- EmailTemplateRendererTest
- OAuth2SuccessHandler
- ai
- AesGcmCryptoService
- AuthSessionDto
- 01 — Research, Live Verification & Architecture Lock (`PulseGuard`)
- PulseGuard v2 Roadmap & Production Hardening — Master Implementation Plan (LOCKED)
- CheckOutcome
- doc 0
- health
- RecoveryCodeService
- Implementation Plan: PulseGuard — Silent Failure Detection & Keep-Alive Uptime Monitor
- manifest.json
- .generateAssistantReply
- Wave A: Zero-Blocker Core UX, `[P0]` Security & Phase-A Pitch Readiness
- Phase 0 Research Consolidation: PulseGuard (`001-silent-failure-monitor`)
- export
- PulseGuard v2 Execution Progress Ledger
- Architecture, Security & Quota Requirements Checklist: PulseGuard
- dependencies
- RealtimeEventBus
- PulseGuard Documentation
- PulseGuard 24/7 Production Hosting & Ops Runbook (Wave D1 / D2)
- .removeEldestEntry
- .computeReport
- Specification Quality Checklist: PulseGuard — Silent Failure Detection & Keep-Alive Uptime Monitor
- Interface Contracts: REST API & Kafka Event Schemas (`PulseGuard v1`)
- Quickstart & Validation Guide: PulseGuard (`001-silent-failure-monitor`)
- PulseGuard — GitHub Copilot & Multi-Model Operating Rules
- 02 — Technical Architecture, Shared Catalog & Contracts (`PulseGuard`)
- vercel.json
- backend.instructions.md
- frontend.instructions.md

## God Nodes (most connected - your core abstractions)
1. `MonitorEntity` - 112 edges
2. `PulseGuardException` - 111 edges
3. `IncidentEntity` - 89 edges
4. `MonitorRepository` - 79 edges
5. `apiRequest()` - 71 edges
6. `UserRepository` - 54 edges
7. `lucide-react` - 52 edges
8. `ErrorCode` - 51 edges
9. `UserEntity` - 50 edges
10. `WorkspaceAccessService` - 49 edges

## Surprising Connections (you probably didn't know these)
- `3. NON-NEGOTIABLE ENGINEERING CONSTRAINTS (verbatim from plan §2)` --references--> `EmailTemplateRenderer`  [INFERRED]
  docs/roadmap/02-execution-orchestration-prompt.md → backend/src/main/java/com/pulseguard/alert/EmailTemplateRenderer.java
- `3. Review Focus — Top 6 Failure Modes Caught in Recon` --references--> `NimbusSecurityConfig`  [INFERRED]
  docs/roadmap/01-v2-master-plan.md → backend/src/main/java/com/pulseguard/auth/NimbusSecurityConfig.java
- `Exposed Endpoints` --references--> `NimbusSecurityConfig`  [INFERRED]
  docs/roadmap/neon-ops-and-recovery.md → backend/src/main/java/com/pulseguard/auth/NimbusSecurityConfig.java
- `11. WAVE A ENTRY DISPATCH (start here)` --references--> `MonitorRepository`  [INFERRED]
  docs/roadmap/02-execution-orchestration-prompt.md → backend/src/main/java/com/pulseguard/monitor/MonitorRepository.java
- `Task A3 — Paired Frontend + Backend Keep-Alive Modal UI (`Feature 1, Solution A`)` --references--> `useCreateMonitorBatch()`  [INFERRED]
  docs/roadmap/01-v2-master-plan.md → frontend/src/features/monitors/useMonitors.ts

## Import Cycles
- None detected.

## Hyperedges (group relationships)
- **GitHub Spec Kit Planning Templates** — specify_templates_checklist_template_doc, specify_templates_constitution_template_doc, specify_templates_plan_template_doc, specify_templates_spec_template_doc, specify_templates_tasks_template_doc [INFERRED 0.95]

## Communities (164 total, 56 thin omitted)

### Community 0 - "NimbusSecurityConfig.java"
Cohesion: 0.11
Nodes (3): NimbusSecurityConfig, OAuth2LoginCustomizer, 9. RECON-CAUGHT FAILURE MODES — do not re-introduce (plan §3)

### Community 1 - "Global ProblemDetail Exception Handling"
Cohesion: 0.11
Nodes (3): RefreshCookieHelper, GlobalExceptionHandler, Task A6 — `[P0]` Auth Brute-Force Rate Limiter, `BCrypt(12)` & Spring Security 7.2 Headers (`[P0].2, 3, 5`)

### Community 2 - "AiAssistantIsolationTest.java"
Cohesion: 0.08
Nodes (8): IncidentSeverity, BREAKING, CRITICAL, INFO, WARNING, HttpMethod, GET, POST

### Community 4 - "tools.jackson.databind.json.JsonMapper"
Cohesion: 0.13
Nodes (18): AiUsageLogRepository, PostMortemController, CooldownService, CheckResultRepository, CheckRollupRepository, JourneyStepRunner, LeaseWorker, DriftCheckProbe (+10 more)

### Community 5 - "SpecKit Agent Workflow Config"
Cohesion: 0.05
Nodes (37): args, inputs, integration, spec, speckit_review_plan_verdict, speckit_review_spec_verdict, default, prompt (+29 more)

### Community 6 - "Alert Consumer & Dispatching"
Cohesion: 0.09
Nodes (4): DispatchResult, ResendEmailClient, WebhookAlertClient, AlertCooldownAndCircuitTest

### Community 7 - "react"
Cohesion: 0.07
Nodes (55): Batch US4-A (Parallel Backend Scheduler Toggle + 5 Disjoint Frontend Feature Slices), zustand@5.1.0, GUEST_PATHS, GuestRoute(), LocationState, LocationState, LoginPage(), OAUTH_ERRORS (+47 more)

### Community 10 - "RefreshSessionEntity"
Cohesion: 0.10
Nodes (4): RefreshResponseDto, SessionDto, RotatedSession, RefreshSessionEntity

### Community 11 - "MonitorService"
Cohesion: 0.13
Nodes (6): MonitorDtos, BatchCreateMonitorsResponse, MonitorDetailDto, UpdateMonitorRequest, MonitorService, MonitorGroupEntity

### Community 12 - "IncidentController.java"
Cohesion: 0.12
Nodes (12): AiController, AuthController, AuthDtos, DeleteAccountRequest, ForgotPasswordRequest, OAuthProvidersDto, RecoveryCodeDto, RecoveryResetRequest (+4 more)

### Community 13 - "NodeKind"
Cohesion: 0.12
Nodes (13): NodeKind, ARRAY, ARRAY_UNKNOWN, MAP, OBJECT, PRIMITIVE, PrimitiveType, BOOLEAN (+5 more)

### Community 14 - "PowerShell SpecKit Helper Scripts"
Cohesion: 0.15
Nodes (20): ConvertTo-AsciiJson(), Find-SpecifyRoot(), Format-SpecKitCommand(), Get-CurrentBranch(), Get-FeaturePathsEnv(), Get-InvokeSeparator(), Get-NormalizedPriority(), Get-Python3Command() (+12 more)

### Community 15 - "Check Results & Outcome Enums"
Cohesion: 0.16
Nodes (9): CheckExecutionDto, CheckResultDto, CheckResultEntity, DriftSeverity, BREAKING, INFO, LEARNING, NONE (+1 more)

### Community 18 - "Frontend Build & Tailwind Tooling"
Cohesion: 0.06
Nodes (39): react-markdown@^10.1.0, remark-gfm@^4.0.1, zod@4.6.7, devDependencies, tailwindcss@4.3.5, @tailwindcss/vite@4.3.5, @types/react@19.3.3, @types/react-dom@19.3.0 (+31 more)

### Community 19 - "MonitorDetailPage.tsx"
Cohesion: 0.12
Nodes (27): Batch F2 (Parallel Shared Backend & Frontend Primitives — 5 Disjoint File Owners), DashboardTelemetryPanel(), MonitorDetailPage(), MonitorSlaAndJourneyPanel(), Props, MonitorsTable(), MonitorsTableProps, formatInterval() (+19 more)

### Community 20 - "Schema Drift Classification"
Cohesion: 0.22
Nodes (10): SchemaDriftClassifier, DriftClassification, DriftSeverity, BREAKING, INFO, LEARNING, NONE, WARNING (+2 more)

### Community 21 - "org.springframework.security.oauth2.jwt.Jwt"
Cohesion: 0.11
Nodes (9): AiAssistantController, DiscoverModelsRequest, SaveApiKeyRequest, SessionController, ChaosStateResponse, CheckRollupDto, MonitorController, MonitorHistoryController (+1 more)

### Community 23 - "Chaos Simulator Controller"
Cohesion: 0.12
Nodes (12): ChaosController, UpdateChaosStateRequest, ChaosStateService, ChaosMode, HEALTHY_JSON, HTTP_500, LATENCY_3S, NON_JSON_HTML (+4 more)

### Community 24 - "Monitor Health State Machine"
Cohesion: 0.19
Nodes (11): MonitorStateMachine, HealthState, CONFIRMED_DOWN, DEGRADED, PAUSED, PENDING, RECOVERED, UP (+3 more)

### Community 29 - "Markdown Section Extraction Utility"
Cohesion: 0.14
Nodes (8): _anchor(), _link_labels(), _main(), replace_section(), SectionCandidate, SectionDiagnostic, SectionReplacementError, validate_section_selector()

### Community 30 - "apiRequest"
Cohesion: 0.15
Nodes (30): Task A5 — Interactive 3-Step Chaos Studio UI (`Feature 6`), ChaosPayloadPreview(), ChaosSimulatorPage(), normalizeUrl(), CHAOS_MODES, ChaosModeOption, useChaosState(), useUpdateChaosMode() (+22 more)

### Community 31 - "types.ts"
Cohesion: 0.07
Nodes (45): ChaosPayloadPreviewProps, FAULT_SUMMARIES, cardStyle(), ChaosWalkthroughStepper(), ChaosWalkthroughStepperProps, ChaosMode, ChaosStateDto, IncidentFilters (+37 more)

### Community 32 - "IncidentEntity"
Cohesion: 0.11
Nodes (12): IncidentSummaryDto, IncidentEntity, IncidentKind, DOWNTIME, SCHEMA_DRIFT, SSL_EXPIRY, IncidentStatus, ACKNOWLEDGED (+4 more)

### Community 34 - "Safe HTTP Prober Execution"
Cohesion: 0.20
Nodes (5): SafeHttpProber, ProbeOutcome, ProbeRequest, TlsCertExtractor, TlsInfo

### Community 35 - "Drift Explainer Service"
Cohesion: 0.19
Nodes (3): AiExplanationDto, DriftExplainerService, JsonNodeConverter

### Community 36 - "GeminiGracefulDegradationTest"
Cohesion: 0.08
Nodes (9): EmbeddingResult, IncidentMemoryEntity, IncidentMemoryRepository, SimilarMemoryProjection, IncidentMemoryService, GeminiGracefulDegradationTest, Batch US5-A (Parallel Backend AI Module vs Frontend AI Observability Slice), Batch US5-B (Sequential AI Hook Integration) (+1 more)

### Community 37 - "Alert Delivery Status Tracking"
Cohesion: 0.18
Nodes (6): AlertDeliveryEntity, DeliveryStatus, CIRCUIT_OPEN, FAILED, SENT, SUPPRESSED_COOLDOWN

### Community 39 - "Alert Channels UI & Hooks"
Cohesion: 0.18
Nodes (18): 3.1 Backend Shared Primitives (`backend/src/main/java/com/pulseguard/common/`), 3.2 Frontend Shared Primitives (`frontend/src/shared/`), 3. Shared Reusable Components & Utilities Catalog (Mandatory Reuse), AlertChannelsPage(), validateDestination(), CreateAlertChannelInput, errorMessage(), TestAlertChannelResult (+10 more)

### Community 40 - "Frontend TypeScript Config"
Cohesion: 0.10
Nodes (19): compilerOptions, allowImportingTsExtensions, isolatedModules, jsx, lib, module, moduleDetection, moduleResolution (+11 more)

### Community 41 - "router.tsx"
Cohesion: 0.07
Nodes (44): Task A7 & A8 — Frontend `[P0]` Routes, Pitch Landing, Legal, Error Boundaries, Theme, Export & Consent-Gated GA4 (`Problem 3`, `[P0].6,7,8`, `[P1].3,4,5`), ForgotPasswordPage(), ResetPasswordPage(), VerifyEmailPage(), LEGAL_CONTENT, LegalPage(), LegalSection, queryClient (+36 more)

### Community 42 - "AI Usage Log Tracking"
Cohesion: 0.14
Nodes (8): AiDtos, AiUsageLogDto, AiUsageLogEntity, OperationType, ASSISTANT_CHAT, DRIFT_EXPLAIN, INCIDENT_EMBED, SIMILARITY_QUERY

### Community 45 - "HealthState"
Cohesion: 0.16
Nodes (12): MonitorCacheHelper, MonitorSummaryDto, HealthState, CONFIRMED_DOWN, DEGRADED, PAUSED, PENDING, RECOVERED (+4 more)

### Community 46 - "OTLP Observability Config"
Cohesion: 0.15
Nodes (15): management, web, otlp, include, export, endpoints, logging, opentelemetry (+7 more)

### Community 47 - "PulseGuardException"
Cohesion: 0.15
Nodes (3): AiUsageSummaryDto, UserDto, PulseGuardException

### Community 49 - "WorkspaceAccessService"
Cohesion: 0.13
Nodes (15): MonitorBatchService, SchedulerController, UpdateSchedulerStatusRequest, SchedulerControlService, SchedulerUpdateResponse, SchedulerSettingRepository, MonitorGroupRepository, StatusPageService (+7 more)

### Community 50 - "Kafka Consumer YAML Config"
Cohesion: 0.12
Nodes (17): auto-offset-reset, group-id, key-deserializer, value-deserializer, bootstrap-servers, consumer, producer, properties (+9 more)

### Community 51 - "Docker Compose Services"
Cohesion: 0.12
Nodes (16): build, env_file, ports, profiles, volumes, context, dockerfile, image (+8 more)

### Community 52 - "MonitorsPage.tsx"
Cohesion: 0.09
Nodes (36): AiObservabilityPage(), formatDate(), formatRate(), formatUsd(), OPERATION_LABELS, WINDOW_OPTIONS, useAiUsage(), formatTime() (+28 more)

### Community 53 - "org.springframework.transaction.annotation.Transactional"
Cohesion: 0.06
Nodes (16): SchedulerStatusResponse, SchedulerSettingEntity, WorkspaceAccess, WorkspaceDtos, AcceptInviteRequest, ActivityLogDto, CreateWorkspaceRequest, InviteDto (+8 more)

### Community 54 - "AlertChannelEntity"
Cohesion: 0.08
Nodes (7): AlertChannelEntity, AlertChannelRepository, AlertConsumer, AlertDeliveryRepository, AlertPayload, CheckEvents, DriftEvent

### Community 55 - "ActionType"
Cohesion: 0.08
Nodes (18): WorkspaceActivityLogEntity, ActionType, BASELINE_PROMOTED, CANARY_RUN, CHAOS_CHANGED, GROUP_CREATED, INCIDENT_RESOLVED, MEMBER_INVITED (+10 more)

### Community 56 - "pulseguard"
Cohesion: 0.08
Nodes (26): base-url, require-verified-email, region, secure, allowed-origin, headers-aes-key-base64, pulseguard, access-ttl-seconds (+18 more)

### Community 57 - ".acceptInvite"
Cohesion: 0.08
Nodes (7): StatusPageController, PublicMonitorStatusDto, PublicStatusPageDto, UpdateStatusPageRequest, WorkspaceEntity, WorkspaceInviteEntity, WorkspaceInviteRepository

### Community 58 - "Schema Drift Classifier Tests"
Cohesion: 0.20
Nodes (3): SchemaDriftClassifierTest, SchemaInfererTest, Review Focus

### Community 59 - "lucide-react"
Cohesion: 0.10
Nodes (36): AI_KEY_QUERY_KEY, AiKeyStatusDto, AssistantMode, AssistantRequest, AssistantResponse, DiscoveredModelDto, ModelCatalogResponse, SaveAiKeyPayload (+28 more)

### Community 60 - "backend"
Cohesion: 0.06
Nodes (36): build, condition, env_file, environment, healthcheck, logging, restart, volumes (+28 more)

### Community 61 - "DeployCanaryService"
Cohesion: 0.12
Nodes (10): DeployCanaryController, DeployCanaryService, CanaryMonitorResult, CanaryRequest, CanaryResponse, CreatedDeployKeyDto, CreateDeployKeyRequest, DeployKeySummaryDto (+2 more)

### Community 62 - "Alert Channel Validation & Types"
Cohesion: 0.23
Nodes (8): AlertChannelController, ChannelType, RESEND_EMAIL, WEBHOOK, AlertDtos, AlertChannelDto, CreateAlertChannelRequest, TestAlertResponse

### Community 63 - "UserRepository"
Cohesion: 0.12
Nodes (23): AuthService, PasswordResetAndVerifyService, RefreshSessionRepository, UserRepository, AiAssistantIsolationTest, ByokModelRoutingAndDiscoveryTest, AuthSecurityHardeningTest, OAuth2RedirectUriTest (+15 more)

### Community 65 - "JPA & Flyway YAML Config"
Cohesion: 0.11
Nodes (18): name, spring, connect-retries, connect-retries-interval, enabled, locations, password, url (+10 more)

### Community 68 - "Check Rollup Hourly Entity"
Cohesion: 0.14
Nodes (3): HourlyRollupRow, CheckRollupEntity, RollupAndRetentionService

### Community 69 - "Common Security & Exception Tests"
Cohesion: 0.22
Nodes (3): CommonPrimitivesTest, TestAdviceController, ValidationPayload

### Community 70 - "Architecture & Anti-Flapping Docs"
Cohesion: 0.25
Nodes (7): Anti-Flapping 4-State Lifecycle, Chaos Target Simulator (/api/v1/chaos/*), 10-Minute Keep-Alive Preset (KEEP_ALIVE_10M), PulseGuard Platform, Background Scheduler Pause/Resume Toggle, PulseGuard Constitution, Spec Kit Constitution Template

### Community 71 - "Provider"
Cohesion: 0.16
Nodes (11): AssistantReplyResult, MultiProviderLlmClient, Provider, ANTHROPIC, GEMINI, GROQ, NVIDIA, OPENAI (+3 more)

### Community 72 - "org.springframework.stereotype.Service"
Cohesion: 0.06
Nodes (12): ConsumerSupport, ErrorCode, ACCESS_DENIED, AI_DISABLED, CONFLICT, INVALID_CREDENTIALS, NOT_FOUND, QUOTA_EXCEEDED (+4 more)

### Community 73 - ".from"
Cohesion: 0.15
Nodes (3): SafeMonitor, LeasedTask, JourneyStep

### Community 74 - "Resilience4j Circuit Breaker Config"
Cohesion: 0.18
Nodes (11): instances, resilience4j, resendAlert, webhookAlert, failure-rate-threshold, sliding-window-size, wait-duration-in-open-state, circuitbreaker (+3 more)

### Community 75 - "Test Environment Secrets Config"
Cohesion: 0.18
Nodes (11): api-key, headers-aes-key-base64, access-ttl-seconds, refresh-ttl-days, secret, pulseguard, ai, crypto (+3 more)

### Community 76 - "Test Kafka SASL Config"
Cohesion: 0.18
Nodes (11): bootstrap-servers, listener, properties, ssl, auto-startup, [sasl.jaas.config], [sasl.mechanism], [security.protocol] (+3 more)

### Community 77 - "org.springframework.stereotype.Component"
Cohesion: 0.13
Nodes (3): AuthRateLimitFilter, MutationRateLimitFilter, UserRateLimiter

### Community 81 - "HikariCP Datasource Pool Config"
Cohesion: 0.17
Nodes (12): hikari, password, url, username, connection-timeout, idle-timeout, initialization-fail-timeout, keepalive-time (+4 more)

### Community 82 - "Test Observability & Redis Config"
Cohesion: 0.22
Nodes (10): otlp, redis, export, management, health, logging, tracing, enabled (+2 more)

### Community 84 - "IncidentController"
Cohesion: 0.36
Nodes (4): IncidentController, IncidentDeliveryDto, IncidentDetailDto, ResolveIncidentRequest

### Community 85 - "Test JPA & Hibernate Config"
Cohesion: 0.25
Nodes (7): enabled, ddl-auto, hibernate, open-in-view, spring, flyway, jpa

### Community 86 - "AiAssistantService"
Cohesion: 0.18
Nodes (10): AiAssistantService, AssistantMode, HELP_GUIDE, INCIDENT_QA, AssistantRequest, AssistantResponse, SimilarIncidentDto, AssistantPromptFactory (+2 more)

### Community 89 - "pulseguard-illustrated-guide.md"
Cohesion: 0.08
Nodes (24): 1. End-to-End Architecture (Kaun Si Cheez Kahan Judti Hai), 2. Authentication, Security & Rate Limiting, 3. Monitors Dashboard & 10-Minute Keep-Alive, 4. Monitor Detail, Virtual Threads Probing & State Machine, 5. Built-In Chaos Simulator (Live Testing Studio), 6. Zero-PII Schema Drift Engine & Incidents, 7. Incident Detail, Structural Diff & Grounded Gemini AI + `pgvector` RAG, 8. Alert Channels (Resend Email + Webhook + Cooldown + Circuit Breaker) (+16 more)

### Community 90 - "Production Redis YAML Config"
Cohesion: 0.33
Nodes (6): redis, repositories, timeout, url, enabled, data

### Community 92 - "Test Redis YAML Config"
Cohesion: 0.40
Nodes (5): redis, repositories, url, enabled, data

### Community 93 - "Test Datasource YAML Config"
Cohesion: 0.40
Nodes (5): driver-class-name, password, url, username, datasource

### Community 95 - "LlmModelCatalogService"
Cohesion: 0.19
Nodes (5): LlmModelCatalogService, CachedModel, DiscoveredModelDto, ModelCatalogResponse, LlmModelCatalogServiceTest

### Community 96 - "Test OTLP Metrics Config"
Cohesion: 0.50
Nodes (4): enabled, otlp, export, metrics

### Community 99 - "Tasks: PulseGuard — Silent Failure Detection & Keep-Alive Uptime Monitor"
Cohesion: 0.10
Nodes (21): Batch F1 (Sequential Flyway Schema Migrations — Canonical `data-model.md` DDL), Batch S1 (Sequential Root Config), Batch S2 (Parallel Project Scaffolds — Disjoint Backend vs Frontend Trees), Batch US1-A (Parallel Domain Models & Probe Engine — Disjoint Packages), Batch US1-B (Sequential Wiring — Lease Worker, Kafka Fan-out & Retention Rollups), Batch US2-A (Parallel Pure Drift Engine + Persistence), Batch US2-B (Sequential Drift Consumer & Accept-Baseline API), Batch US3-A (Parallel Alert Module vs Chaos Simulator Module) (+13 more)

### Community 100 - "DashboardTelemetryPanel.tsx"
Cohesion: 0.15
Nodes (16): fmtShortTime(), SAMPLE_PREVIEW, HIGHLIGHTS, LandingPitchPage(), LandingProductPreview(), PREVIEW_POINTS, LandingPitchPage, LiveTelemetryChart() (+8 more)

### Community 101 - "MonitorFormModal.tsx"
Cohesion: 0.19
Nodes (18): FormDraft, initDraft(), MonitorFormModal(), MonitorFormModalProps, buildBatchPayload(), createDefaultStackRows(), FormMode, HeaderPair (+10 more)

### Community 104 - "AuthActionTokenEntity"
Cohesion: 0.18
Nodes (5): AuthActionTokenEntity, Purpose, RESET_PASSWORD, VERIFY_EMAIL, AuthActionTokenRepository

### Community 105 - "ServerLlmFallbackChain"
Cohesion: 0.21
Nodes (3): ServerLlmFallbackChain, Candidate, ServerLlmFallbackChainTest

### Community 107 - "SettingsPage.tsx"
Cohesion: 0.18
Nodes (14): ActiveSessionsCard(), fmtDate(), SESSIONS_QUERY_KEY, RecoveryCodeCard(), SettingsPage(), SettingsTab, TABS, useWorkspaceActivity() (+6 more)

### Community 109 - "README.md"
Cohesion: 0.23
Nodes (3): 1. Pending Task (Next Focus), 2. Hard Constraints & Explicit Exclusions, SilentCore Roadmap — Pending Work

### Community 110 - "PulseGuard v2 — Execution Orchestration Prompt (LOCKED)"
Cohesion: 0.12
Nodes (15): 0. YOUR MISSION, 10. REPORTING CONTRACT, 11. WAVE A ENTRY DISPATCH (start here), 1. REQUIRED SUB-SKILLS (read before ANY write), 2. GRAVITAS INVARIANTS — non-negotiable, per task, 3. NON-NEGOTIABLE ENGINEERING CONSTRAINTS (verbatim from plan §2), 4. OWNER (MANUAL) vs AGENT (AUTONOMOUS) SPLIT — LOCKED (Q2), 5. VERIFICATION GATES — run these after EVERY task (plan §7) (+7 more)

### Community 121 - "Neon PostgreSQL Operations, `-pooler` Split & Recovery Runbook"
Cohesion: 0.14
Nodes (13): 1. Neon `-pooler` vs Direct Connection Split (Flyway Safety), 2. Health Probes & Cold-Start Resilience (`/actuator/health/*`), 3. Neon Backup & Branch Restore Drill (PITR), 4. Drill Verification Log, A. Instant Branch Restore Drill (Zero Production Impact), B. Production Cutover & Rollback Procedure (Real Incident), C. Portable Logical Backup (`pg_dump` Over Direct Host Only), Exposed Endpoints (+5 more)

### Community 122 - "2. Canonical Entities & Constrained Fields"
Cohesion: 0.14
Nodes (14): 1. Entity-Relationship Overview, 2.1 `User` (`users` table), 2.2 `RefreshSession` (`refresh_sessions` table), 2.3 `SchedulerSetting` (`scheduler_settings` table), 2.4 `Monitor` (`monitors` table), 2.5 `CheckResult` (`check_results` — 48h retention) & `CheckRollup` (`check_rollups` — hourly summary), 2.6 `SchemaBaseline` (`schema_baselines` table), 2.7 `Incident` (`incidents` table) & `IncidentMemory` (`incident_memories` table) (+6 more)

### Community 123 - "User Scenarios & Testing *(mandatory)*"
Cohesion: 0.14
Nodes (14): Assumptions, Edge Cases, Feature Specification: PulseGuard — Silent Failure Detection & Keep-Alive Uptime Monitor, Functional Requirements, Key Entities, Measurable Outcomes, Requirements *(mandatory)*, Success Criteria *(mandatory)* (+6 more)

### Community 125 - "PinnedHttpClientFactory"
Cohesion: 0.33
Nodes (3): PinnedHttpClientFactory, IoSupplier, ResolvedTarget

### Community 126 - "PulseGuard: Honest Project Review, Verification & Improved Plan"
Cohesion: 0.15
Nodes (12): 1. Verification: Maine apne hi claims check kiye, 2. Original Plan ki Verification: Kya sahi tha, kya galat, 3. Saare 7 Innovations ka Verdict, 4. Agar sirf EK innovation chunna ho: **Silent Failure Detection**, 5. Khud se Sawaal (Self-Interrogation), 6. Audience: Ye kiske liye hai?, 7. Improved Architecture (v1 → v1.5), 8. Revised Phases (har phase ka "Done" clear hai) (+4 more)

### Community 127 - "services"
Cohesion: 0.15
Nodes (12): key, sync, value, services, dockerContext, dockerfilePath, envVars, healthCheckPath (+4 more)

### Community 130 - "ai"
Cohesion: 0.17
Nodes (12): api-key, embedding-dimensions, embedding-model, fallback-keys, groq-api-key, groq-model, model, nvidia-api-key (+4 more)

### Community 132 - "AuthSessionDto"
Cohesion: 0.36
Nodes (4): AuthSessionDto, LoginRequest, IssuedSession, RequestMetadata

### Community 133 - "01 — Research, Live Verification & Architecture Lock (`PulseGuard`)"
Cohesion: 0.18
Nodes (11): 01 — Research, Live Verification & Architecture Lock (`PulseGuard`), 1. Project Scope Lock & Spec Engine Routing, 2. Verified Tech Stack Table, 3. Architecture Decision Log (ADR), 4. Verified API & Configuration Signatures (Zero-Guess Reference for Stage 2), 5. Pre-Mortem Risk & Mitigation Register, 6. Coding-Quality Guardrails for Stage 2 (`constitution.md` & `tasks.md`), A. Backend (`backend/` — Java 21 + Spring Boot 4.2.0) (+3 more)

### Community 134 - "PulseGuard v2 Roadmap & Production Hardening — Master Implementation Plan (LOCKED)"
Cohesion: 0.18
Nodes (11): 1. Locked Owner Decisions (Sumeet Sign-Off — 2026-12-14), 2. Global Constraints & Gravitas Policy Record, 3. Review Focus — Top 6 Failure Modes Caught in Recon, 4. Owner (Manual) vs AI Agent (Autonomous) Execution Split, 5. Architecture & Wave Dependency Graph, 7. Verification Gates (Required After Every Task When Coding Begins), A. Responsibility Matrix, B. Manual Owner Playbook (Exact Checklist for Sumeet When Deploying / Enabling External Services) (+3 more)

### Community 135 - "CheckOutcome"
Cohesion: 0.20
Nodes (8): CheckOutcome, BODY_TOO_LARGE, DEGRADED_LATENCY, HTTP_ERROR, NETWORK_ERROR, SSRF_BLOCKED, SUCCESS, TIMEOUT

### Community 136 - "doc 0"
Cohesion: 0.20
Nodes (9): on-profile, activate, doc 0, doc 1, server, spring, forward-headers-strategy, port (+1 more)

### Community 137 - "health"
Cohesion: 0.20
Nodes (10): management, health, readiness, group, probes, show-details, validate-group-membership, endpoint (+2 more)

### Community 139 - "Implementation Plan: PulseGuard — Silent Failure Detection & Keep-Alive Uptime Monitor"
Cohesion: 0.22
Nodes (9): Complexity Tracking, Constitution Check, Documentation (this feature), Global Constraints, Implementation Plan: PulseGuard — Silent Failure Detection & Keep-Alive Uptime Monitor, Project Structure, Source Code (repository root: `D:\codes\PulseGuard`), Summary (+1 more)

### Community 140 - "manifest.json"
Cohesion: 0.22
Nodes (8): background_color, description, display, icons, name, short_name, start_url, theme_color

### Community 142 - "Wave A: Zero-Blocker Core UX, `[P0]` Security & Phase-A Pitch Readiness"
Cohesion: 0.25
Nodes (8): 6. Wave-by-Wave Task Blueprints (Swarm-Ready, Disjoint File Ownership), Task A1 — Branded HTML Email Alerts & `List-Unsubscribe` (`Feature 5` + `[P1].3`), Task A2 — Batch Multi-Endpoint Monitor Creation Backend (`Feature 1, Solution A`), Task A3 — Paired Frontend + Backend Keep-Alive Modal UI (`Feature 1, Solution A`), Task A4 — Per-User Chaos Isolation, Live Telemetry & `SsrfGuard` UUID Allowlist (`Feature 6`), Wave A: Zero-Blocker Core UX, `[P0]` Security & Phase-A Pitch Readiness, Wave C: Grouped Dashboards & Collaborative Team Workspaces (`Feature 1B` + `Feature 4`), Wave D: External-Blocked Hosting Ops, Phase-C Caps & Opt-In AI-Opinion Backlog (`Q5` Locked)

### Community 143 - "Phase 0 Research Consolidation: PulseGuard (`001-silent-failure-monitor`)"
Cohesion: 0.25
Nodes (7): Decision 1: Backend Runtime & Framework Generation, Decision 2: Stateless Authentication Without Jackson 2 Classpath Clash, Decision 3: Storage-Safe Hybrid Cloud Free-Tier Data Plane + `D:` Drive Local Redirection, Decision 4: Value-Free Structural Schema Inference & 10-Minute Keep-Alive, Decision 5: Optional Grounded Gemini AI + Hibernate 7 `pgvector` Incident Memory, Decision 6: Frontend SPA Stack, Phase 0 Research Consolidation: PulseGuard (`001-silent-failure-monitor`)

### Community 144 - "export"
Cohesion: 0.29
Nodes (7): enabled, headers, url, Authorization, otlp, export, metrics

### Community 145 - "PulseGuard v2 Execution Progress Ledger"
Cohesion: 0.29
Nodes (6): Baseline, PulseGuard v2 Execution Progress Ledger, Wave A — Zero-Blocker Core UX, `[P0]` Security & Phase-A Pitch, Wave B — Secure AI Assistant + BYOK, `HttpOnly` Cookie, Neon Split & OAuth2, Wave C — Grouped Dashboards & Collaborative Team Workspaces, Wave D — Hosting Ops & Opt-In Backlog

### Community 146 - "Architecture, Security & Quota Requirements Checklist: PulseGuard"
Cohesion: 0.29
Nodes (7): Architecture, Security & Quota Requirements Checklist: PulseGuard, Cloud Quota, Storage & Swarm Readiness Consistency, Edge Cases & Graceful Degradation, Notes, Requirement Clarity & Measurability, Requirement Completeness, Security & Privacy Boundaries

### Community 147 - "dependencies"
Cohesion: 0.29
Nodes (7): dependencies, lucide-react@1.90.0, react@19.3.1, react-dom@19.3.1, react-router@8.5.4, @tanstack/react-query@5.108.7, react-dom

### Community 150 - "PulseGuard Documentation"
Cohesion: 0.33
Nodes (6): `001-silent-failure-monitor`, Architecture & Guides (`docs/architecture/`, `docs/guide/`), Feature Specifications (`docs/specs/`), Getting Started, PulseGuard Documentation, Roadmap, Governance & Codebase Graph

### Community 151 - "PulseGuard 24/7 Production Hosting & Ops Runbook (Wave D1 / D2)"
Cohesion: 0.33
Nodes (5): 1. Supported Free / Low-Cost VM Targets, 2. Swap Setup (Required on `1 GB` VMs like `e2-micro`), 3. Firewall, DNS & Deployment Steps, 4. Phase C Public Signup Quota Cap (`D2`), PulseGuard 24/7 Production Hosting & Ops Runbook (Wave D1 / D2)

### Community 154 - ".computeReport"
Cohesion: 0.70
Nodes (3): MonitorSlaService, DailySlaBucket, SlaReportDto

### Community 155 - "Specification Quality Checklist: PulseGuard — Silent Failure Detection & Keep-Alive Uptime Monitor"
Cohesion: 0.40
Nodes (5): Content Quality, Feature Readiness, Notes, Requirement Completeness, Specification Quality Checklist: PulseGuard — Silent Failure Detection & Keep-Alive Uptime Monitor

### Community 156 - "Interface Contracts: REST API & Kafka Event Schemas (`PulseGuard v1`)"
Cohesion: 0.40
Nodes (5): 1. Authentication & Scheduler Control Endpoints, 2. Monitor, Check & Schema Drift Endpoints, 3. Incidents, Alert Channels, AI & Chaos Simulator Endpoints, 4. Aiven Kafka Event Contracts (Strictly 3 Topics Max), Interface Contracts: REST API & Kafka Event Schemas (`PulseGuard v1`)

### Community 157 - "Quickstart & Validation Guide: PulseGuard (`001-silent-failure-monitor`)"
Cohesion: 0.40
Nodes (5): 1. Mandatory `D:`-Drive Storage Protection (Before Installing Docker or Building), 2. Cloud Free-Tier Credentials Checklist (`.env` Variables), 3. Running & Verifying Locally (Post-Coding Validation), 4. End-to-End Acceptance Validation Scenarios, Quickstart & Validation Guide: PulseGuard (`001-silent-failure-monitor`)

### Community 158 - "PulseGuard — GitHub Copilot & Multi-Model Operating Rules"
Cohesion: 0.40
Nodes (4): 1. Session Workflow (Anti-Context-Loss), 2. Hard Engineering Invariants, 3. Mandatory Verification Commands (PowerShell, Windows), PulseGuard — GitHub Copilot & Multi-Model Operating Rules

### Community 159 - "02 — Technical Architecture, Shared Catalog & Contracts (`PulseGuard`)"
Cohesion: 0.50
Nodes (4): 02 — Technical Architecture, Shared Catalog & Contracts (`PulseGuard`), 1. System Architecture Diagram, 2. Core Data Flow: Silent `200 OK` Failure & 10-Minute Keep-Alive Check, 4. Security, Quota & Storage Boundaries

## Knowledge Gaps
- **118 isolated node(s):** `com.pulseguard:pulseguard-backend`, `INCIDENT_QA`, `HELP_GUIDE`, `DRIFT_EXPLAIN`, `INCIDENT_EMBED` (+113 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 852 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **56 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `GlobalExceptionHandler` connect `Global ProblemDetail Exception Handling` to `AiAssistantIsolationTest.java`, `MonitorDetailPage.tsx`, `Common Security & Exception Tests`, `Alert Channels UI & Hooks`?**
  _High betweenness centrality (0.059) - this node is a cross-community bridge._
- **What connects `com.pulseguard:pulseguard-backend`, `INCIDENT_QA`, `HELP_GUIDE` to the rest of the system?**
  _118 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `NimbusSecurityConfig.java` be split into smaller, more focused modules?**
  _Cohesion score 0.10804597701149425 - nodes in this community are weakly interconnected._
- **Why does `MonitorRepository` connect `tools.jackson.databind.json.JsonMapper` to `AiAssistantIsolationTest.java`, `Alert & AI Persistence Repositories`, `Alert Consumer & Dispatching`, `Monitor Entity & DTO Mapping`, `MonitorService`, `IncidentController.java`, `Wave A: Zero-Blocker Core UX, `[P0]` Security & Phase-A Pitch Readiness`, `org.springframework.security.oauth2.jwt.Jwt`, `IncidentEntity`, `Drift Explainer Service`, `GeminiGracefulDegradationTest`, `WorkspaceAccessService`, `AlertChannelEntity`, `DeployCanaryService`, `UserRepository`, `org.springframework.stereotype.Service`, `IncidentController`, `AiAssistantService`, `Tasks: PulseGuard — Silent Failure Detection & Keep-Alive Uptime Monitor`, `PulseGuard v2 — Execution Orchestration Prompt (LOCKED)`, `.rejectsBatchExceedingQuotaWithZeroNewInsertsAndSerializesConcurrentBatches`?**
  _High betweenness centrality (0.055) - this node is a cross-community bridge._
- **Should `Global ProblemDetail Exception Handling` be split into smaller, more focused modules?**
  _Cohesion score 0.10887949260042283 - nodes in this community are weakly interconnected._
- **Why does `PulseGuardException` connect `PulseGuardException` to `OAuth2SuccessHandler`, `Global ProblemDetail Exception Handling`, `AiAssistantIsolationTest.java`, `AuthSessionDto`, `Alert Consumer & Dispatching`, `RefreshSessionEntity`, `RecoveryCodeService`, `IncidentController.java`, `MonitorService`, `org.springframework.security.oauth2.jwt.Jwt`, `OAuth2SuccessHandler.java`, `Prober & Crypto Unit Tests`, `IncidentEntity`, `GeminiClientAdapter`, `WorkspaceAccessService`, `org.springframework.transaction.annotation.Transactional`, `.acceptInvite`, `DeployCanaryService`, `Alert Channel Validation & Types`, `UserEntity`, `Provider`, `org.springframework.stereotype.Service`, `.processCheckEvent`, `SSRF Guard Validation Tests`, `AiAssistantService`, `LlmModelCatalogService`, `AuthActionTokenEntity`, `ServerLlmFallbackChain`, `UserApiKeyService`, `LlmModelCatalogServiceTest.java`?**
  _High betweenness centrality (0.052) - this node is a cross-community bridge._
- **Should `AiAssistantIsolationTest.java` be split into smaller, more focused modules?**
  _Cohesion score 0.07502799552071669 - nodes in this community are weakly interconnected._