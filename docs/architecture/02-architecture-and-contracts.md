# 02 — Technical Architecture, Shared Catalog & Contracts (`PulseGuard`)

> **Source of Truth Alignment:** Strict derivative of [`docs/01-research-verification.md`](./01-research-verification.md), [`.specify/memory/constitution.md`](../.specify/memory/constitution.md), [`specs/001-silent-failure-monitor/data-model.md`](../specs/001-silent-failure-monitor/data-model.md), and [`specs/001-silent-failure-monitor/contracts/rest-and-events.md`](../specs/001-silent-failure-monitor/contracts/rest-and-events.md).

---

## 1. System Architecture Diagram

```mermaid
flowchart TD
    subgraph Client ["Frontend SPA (React 19.3 + Vite 8.4 + Tailwind 4.3)"]
        Router["React Router 8.5 (ProtectedRoute)"]
        TQ["TanStack Query 5.108 (15s Active Poll)"]
        ZS["Zustand 5.1 (Auth & UI Filter State)"]
    end

    subgraph App ["Spring Boot 4.2.0 Modular Monolith (Java 21 Virtual Threads)"]
        Sec["Spring Security 7.2 (Nimbus JWT + Refresh Rotation)"]
        Ctrl["REST Controllers (/api/v1/*)"]
        Sched["Pauseable Check Lease Worker (SKIP LOCKED)"]
        Probe["SafeHttpProber (SsrfGuard + TLS Expiry + 1MB Cap)"]
        Infer["SchemaInferer & DriftClassifier (Jackson 3 AST)"]
        SM["Anti-Flapping State Machine Consumer"]
        AlertSvc["Alert Dispatcher (Resilience4j 2.4 + Cooldown)"]
        AISvc["Optional Gemini 2.6 Adapter (Explainer + RAG)"]
        Chaos["Built-in Chaos Simulator (/api/v1/chaos/*)"]
    end

    subgraph Cloud ["Cloud Free-Tier Data & Ops Plane"]
        Neon[("Neon PostgreSQL + pgvector (1GB / 100 CU-h)")]
        Upstash[("Upstash Redis TLS (rediss:// 500K cmds/mo)")]
        Aiven["Aiven Free Kafka (SASL_SSL, 3 Topics)"]
        Resend["Resend Email API (4.33.0 — Personal Alerts)"]
        Gemini["Google Gemini API (gemini-4-hydrogen + embedding-001)"]
        Grafana["Grafana Cloud Free (OTLP Push <= 10k Series)"]
    end

    Router --> TQ --> Sec --> Ctrl
    ZS --> Router
    Ctrl --> Neon
    Ctrl --> Upstash
    Sched -->|If schedulerEnabled| Neon
    Sched --> Probe
    Probe -.->|Demo Target| Chaos
    Probe --> Infer -->|pulseguard.check.results| Aiven
    Aiven --> SM
    Aiven --> Infer
    SM --> Neon
    SM --> Upstash
    SM -->|pulseguard.state.alerts| Aiven
    Infer -->|pulseguard.drift.events| Aiven
    Aiven --> AlertSvc
    AlertSvc --> Upstash
    AlertSvc --> Resend
    Aiven --> AISvc
    AISvc --> Gemini
    AISvc --> Neon
    App -->|spring-boot-starter-opentelemetry| Grafana
```

---

## 2. Core Data Flow: Silent `200 OK` Failure & 10-Minute Keep-Alive Check

```mermaid
sequenceDiagram
    participant W as "LeaseWorker (Virtual Thread)"
    participant PG as "Neon Postgres (pgvector)"
    participant P as "SafeHttpProber + SsrfGuard"
    participant K as "Aiven Kafka (3 Topics)"
    participant D as "SchemaDriftClassifier"
    participant R as "Upstash Redis (TLS)"
    participant E as "Resend Email + Gemini AI"

    W->>PG: Check SchedulerSetting.schedulerEnabled & Lease due Monitors (SKIP LOCKED)
    PG-->>W: Leased Monitors (Standard 30s+ or KEEP_ALIVE_10M 600s)
    W->>P: Probe URL (Decrypt AES-GCM headers, resolve DNS, verify IP not private/metadata)
    P-->>W: HTTP 200 OK (Latency 138ms, SSL 62d, JSON stream <= 1MB)
    W->>D: Extract Value-Free Structural AST (discard raw values immediately)
    W->>K: Publish CheckResultEvent (pulseguard.check.results)
    K->>D: Consume CheckResultEvent & load active SchemaBaseline (sampleCount=5)
    D->>D: Compare AST -> Missing required path $.data.tracking_id -> BREAKING
    D->>PG: Open SCHEMA_DRIFT Incident + invalidate Redis 15s summary cache
    D->>K: Publish DriftEvent (pulseguard.drift.events)
    K->>E: AlertConsumer acquires Redis SET NX EX (15m cooldown) -> Sends 1 Resend Email
    K->>E: If GOOGLE_API_KEY set -> Fetch top-3 pgvector memories + Gemini grounded JSON explanation + log AiUsageLog
```

---

## 3. Shared Reusable Components & Utilities Catalog (Mandatory Reuse)

> **Rule for Parallel `/swarm` Workers:** Coding agents MUST import these exact shared modules instead of re-implementing crypto, SSRF checks, error formatting, HTTP interceptors, or UI badges inside feature folders.

### 3.1 Backend Shared Primitives (`backend/src/main/java/com/pulseguard/common/`)

| File | Exact Class / Record | Single Responsibility & Key Signatures |
| :--- | :--- | :--- |
| `GlobalExceptionHandler.java` | `GlobalExceptionHandler` (`@RestControllerAdvice`) | Maps `PulseGuardException`, `MethodArgumentNotValidException`, `AccessDeniedException`, and `SsrfBlockedException` to RFC 7807 `ProblemDetail` (`type`, `title`, `status`, `detail`, `errorCode`, `fieldErrors`). |
| `PulseGuardException.java` | `PulseGuardException`, `ErrorCode` enum | Domain exception hierarchy (`NOT_FOUND`, `QUOTA_EXCEEDED`, `SSRF_BLOCKED`, `INVALID_CREDENTIALS`, `TOKEN_REUSED`, `AI_DISABLED`, `VALIDATION_FAILED`). |
| `AesGcmCryptoService.java` | `AesGcmCryptoService` | `byte[] encryptJsonMap(Map<String,String> headers)` and `Map<String,String> decryptJsonMap(byte[] blob)` using 256-bit AES-GCM with fresh 12-byte `SecureRandom` IV per write (`12B IV \|\| ciphertext \|\| 16B tag`) via Jackson 3 `JsonMapper`. |
| `SsrfGuard.java` | `SsrfGuard` | `URI validateAndResolve(String rawUrl, boolean allowLocalChaosInDev)`: enforces `http`/`https`, resolves `InetAddress.getAllByName`, blocks loopback (`127.0.0.0/8`, `::1`), RFC1918 (`10/8`, `172.16/12`, `192.168/16`), link-local (`169.254.0.0/16`, `fe80::/10`), CGNAT (`100.64.0.0/10`), multicast, IPv6 ULA (`fc00::/7`), and IPv4-mapped IPv6 (`::ffff:0:0/96`). |
| `SecurityActor.java` | `SecurityActor` | `UUID currentUserId(Jwt jwt)` helper extracting authenticated `User.id` from Spring Security `@AuthenticationPrincipal Jwt`. |
| `TelemetryMeters.java` | `TelemetryMeters` | Central low-cardinality Micrometer meter factory (`pulseguard.checks.total`, `pulseguard.checks.latency`, `pulseguard.scheduler.lag.seconds`, `pulseguard.drift.total`, `pulseguard.alerts.total`). Enforces allowed tags ONLY (`outcome`, `severity`, `channel_type`, `delivery_status`). |

### 3.2 Frontend Shared Primitives (`frontend/src/shared/`)

| File | Exact Export(s) | Single Responsibility & Props / Contract |
| :--- | :--- | :--- |
| `api/apiClient.ts` | `apiRequest<T>(path, options)` | Typed `fetch` wrapper attaching `Bearer` token from `authStore`, parsing RFC 7807 `ProblemDetail` into `ApiError`, and performing single-flight `/api/v1/auth/refresh` token rotation on `401`. |
| `api/queryKeys.ts` | `queryKeys` | Canonical TanStack Query key factory: `monitors.all`, `monitors.detail(id)`, `monitors.checks(id)`, `monitors.rollups(id)`, `incidents.list(filters)`, `incidents.detail(id)`, `alerts.all`, `scheduler.status`, `chaos.state`, `ai.usage`. |
| `api/types.ts` | Shared TS interfaces | Exact TypeScript mirrors of REST DTOs in `contracts/rest-and-events.md` (`MonitorSummaryDto`, `IncidentDetailDto`, `StructuralDiffItem`, `AiExplanationDto`, `ProblemDetail`). |
| `store/authStore.ts` | `useAuthStore` | Zustand `5.1.0` curried store (`create<AuthState>()(persist(...))`) managing `user`, `accessToken`, `refreshToken`, `setSession`, and `clearSession`. |
| `store/uiStore.ts` | `useUiStore` | Zustand store for active monitor filters, modal open state, and toast notifications. |
| `ui/AppShell.tsx` | `AppShell` | Responsive sidebar + top bar displaying global **Scheduler Active / Paused** switch (`FR-013`) and `<Outlet />` from `"react-router"`. |
| `ui/StatusBadge.tsx` | `StatusBadge` | Renders semantic pill for `UP` \| `DEGRADED` \| `CONFIRMED_DOWN` \| `RECOVERED` \| `PAUSED` \| `PENDING`. |
| `ui/SeverityBadge.tsx` | `SeverityBadge` | Renders pill for `NONE` \| `LEARNING` \| `INFO` \| `WARNING` \| `BREAKING` \| `CRITICAL`. |
| `ui/StatCard.tsx` | `StatCard` | Compact KPI metric card (`label`, `value`, `subtext?`, `tone?`). |
| `ui/JsonSchemaDiffView.tsx` | `JsonSchemaDiffView` | Renders before/after value-free structural path changes (`REQUIRED_FIELD_REMOVED`, `TYPE_CHANGED`, `NEW_OPTIONAL_FIELD`) with color-coded severity rows and zero raw PII. |
| `ui/EmptyState.tsx` & `ConfirmDialog.tsx` | `EmptyState`, `ConfirmDialog` | Standard zero-data callout and destructive-action confirmation modal. |

---

## 4. Security, Quota & Storage Boundaries

1. **Zero-PII Schema AST Rule:** `SafeHttpProber` parses JSON streams into Jackson 3 `JsonNode` in memory, passes it directly to `SchemaInferer.inferSample(JsonNode)`, and drops the `byte[]`/`JsonNode` reference before creating `CheckResultEvent`. Neither PostgreSQL, Kafka, Redis, nor application logs ever receive literal field values from monitored targets.
2. **Upstash Redis Command Budget Guardrail (`<= 500K/mo`):**
   - Healthy steady-state checks (`UP -> UP`, `driftSeverity = NONE`) perform **0 Redis writes**.
   - Redis is called ONLY for:
     - `GET pulseguard:dash:{userId}` (`15s` TTL summary read-cache; invalidated `DEL` only on monitor CRUD or state/drift transition).
     - `SET pulseguard:cooldown:{monitorId}:{kind} 1 NX EX {cooldownSeconds}` before dispatching Resend/Webhook alerts.
     - Per-user API mutation/check-now rate-limit counter (`INCR` + `EXPIRE 60s`).
3. **Neon `100 CU-Hours/mo` Budget Guardrail:**
   - HikariCP pool capped at `maximum-pool-size: 5`, `minimum-idle: 0`, `idle-timeout: 60000`, `max-lifetime: 240000` (`4m`), `keepalive-time: 0` — allowing Neon serverless compute to scale to zero 5 minutes after the owner pauses the scheduler or stops the local app.
4. **Host `C:` Drive Protection (`16.31 GB` free on `C:` vs `203.75 GB` on `D:`):**
   - All project artifacts stay under `D:\codes\PulseGuard`, caches under `D:\caches\`, and future Docker WSL storage under `D:\DockerData` as detailed in [`quickstart.md`](../specs/001-silent-failure-monitor/quickstart.md).
