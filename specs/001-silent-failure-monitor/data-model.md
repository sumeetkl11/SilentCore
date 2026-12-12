# Canonical Data Model: PulseGuard (`001-silent-failure-monitor`)

> **Authority Note:** This document is the canonical source for all entities, relationships, state transitions, and field constraints (`max/min length`, `nullable/required`, `enum values`, `numeric ranges`, and `vector dimensions`). Implementing tasks in `tasks.md` explicitly cite `data-model.md` + `Entity.field`.

---

## 1. Entity-Relationship Overview

```mermaid
erDiagram
    User ||--o{ RefreshSession : "owns"
    User ||--o{ Monitor : "manages"
    User ||--o{ AlertChannel : "configures"
    User ||--o{ AiUsageLog : "accrues"
    User ||--|| SchedulerSetting : "controls"
    Monitor ||--o{ CheckResult : "produces (48h)"
    Monitor ||--o{ CheckRollup : "aggregates (hourly)"
    Monitor ||--o{ SchemaBaseline : "versions"
    Monitor ||--o{ Incident : "opens"
    Incident ||--o| IncidentMemory : "embeds on resolve"
    Incident ||--o{ AlertDelivery : "triggers"
    AlertChannel ||--o{ AlertDelivery : "delivers via"
```

---

## 2. Canonical Entities & Constrained Fields

### 2.1 `User` (`users` table)
| Field (`Entity.field`) | Type | Nullability | Constraints & Validation Rules |
| :--- | :--- | :--- | :--- |
| `User.id` | `UUID` | `NOT NULL` | Primary key (`gen_random_uuid()`). |
| `User.email` | `VARCHAR(254)` | `NOT NULL` | `UNIQUE`, trimmed lowercase, valid RFC 5322 email, `length 5..254`. |
| `User.passwordHash` | `VARCHAR(120)` | `NOT NULL` | BCrypt (`strength >= 10`) hash; raw input password `length 8..72` (validated at DTO boundary, never stored). |
| `User.displayName` | `VARCHAR(80)` | `NOT NULL` | Non-blank trimmed string, `length 2..80`. |
| `User.monitorQuota` | `INTEGER` | `NOT NULL` | Default `25`, range `1..100` (`FR-020`). |
| `User.createdAt` | `TIMESTAMPTZ` | `NOT NULL` | Default `now()`, immutable. |

### 2.2 `RefreshSession` (`refresh_sessions` table)
| Field (`Entity.field`) | Type | Nullability | Constraints & Validation Rules |
| :--- | :--- | :--- | :--- |
| `RefreshSession.id` | `UUID` | `NOT NULL` | Primary key. |
| `RefreshSession.userId` | `UUID` | `NOT NULL` | Foreign key -> `users.id` (`ON DELETE CASCADE`). |
| `RefreshSession.tokenHash` | `CHAR(64)` | `NOT NULL` | `UNIQUE`, hex-encoded SHA-256 hash of opaque 256-bit refresh token. |
| `RefreshSession.expiresAt` | `TIMESTAMPTZ` | `NOT NULL` | Must be `> createdAt`, max TTL `7 days`. |
| `RefreshSession.revokedAt` | `TIMESTAMPTZ` | `NULL` | Populated upon rotation, logout, or reuse detection. |

### 2.3 `SchedulerSetting` (`scheduler_settings` table)
| Field (`Entity.field`) | Type | Nullability | Constraints & Validation Rules |
| :--- | :--- | :--- | :--- |
| `SchedulerSetting.userId` | `UUID` | `NOT NULL` | Primary key & FK -> `users.id` (`ON DELETE CASCADE`). |
| `SchedulerSetting.schedulerEnabled` | `BOOLEAN` | `NOT NULL` | Default `true`; when `false`, background periodic leasing halts for this user (`FR-013`). |
| `SchedulerSetting.updatedAt` | `TIMESTAMPTZ` | `NOT NULL` | Updated on every pause/resume toggle. |

### 2.4 `Monitor` (`monitors` table)
| Field (`Entity.field`) | Type | Nullability | Constraints & Validation Rules |
| :--- | :--- | :--- | :--- |
| `Monitor.id` | `UUID` | `NOT NULL` | Primary key. |
| `Monitor.userId` | `UUID` | `NOT NULL` | FK -> `users.id` (`ON DELETE CASCADE`), indexed with `next_check_at`. |
| `Monitor.name` | `VARCHAR(120)` | `NOT NULL` | Non-blank, `length 2..120`. |
| `Monitor.targetUrl` | `VARCHAR(2048)` | `NOT NULL` | Scheme strictly `http` or `https`, `length 10..2048`, SSRF-validated (`FR-004`). |
| `Monitor.httpMethod` | `VARCHAR(10)` | `NOT NULL` | Enum: `GET`, `POST`. |
| `Monitor.requestBody` | `TEXT` | `NULL` | Allowed only when `httpMethod = POST`, max `16384` chars (`16 KB`). |
| `Monitor.encryptedHeaders` | `BYTEA` | `NULL` | AES-256-GCM ciphertext (`12-byte IV || ciphertext || 16-byte auth tag`) of JSON header map; max `20` headers (`FR-003`). |
| `Monitor.headerNamesPreview` | `JSONB` | `NOT NULL` | Default `'[]'::jsonb`; array of header key names ONLY (zero secret values). |
| `Monitor.presetMode` | `VARCHAR(20)` | `NOT NULL` | Enum: `STANDARD`, `KEEP_ALIVE_10M` (`FR-002`). When `KEEP_ALIVE_10M`, `intervalSeconds` defaults to `600`. |
| `Monitor.intervalSeconds` | `INTEGER` | `NOT NULL` | Range `30..86400` (`30s` min to prevent DDoS abuse; `600s` for 10-Minute Keep-Alive). |
| `Monitor.degradedLatencyMs` | `INTEGER` | `NOT NULL` | Default `1500`, range `100..9500`, must be `< timeoutMs`. |
| `Monitor.timeoutMs` | `INTEGER` | `NOT NULL` | Default `8000`, range `500..10000` (hard max `10s`). |
| `Monitor.driftDetectionEnabled` | `BOOLEAN` | `NOT NULL` | Default `true` for JSON APIs; `false` optional for plain HTML Keep-Alive websites. |
| `Monitor.healthState` | `VARCHAR(20)` | `NOT NULL` | Enum: `UP`, `DEGRADED`, `CONFIRMED_DOWN`, `RECOVERED`, `PAUSED`, `PENDING`. Default `PENDING`. |
| `Monitor.consecutiveFailures` | `INTEGER` | `NOT NULL` | Default `0`, range `0..100000`. |
| `Monitor.sslDaysRemaining` | `INTEGER` | `NULL` | Populated for `https` targets; range `-3650..3650`. |
| `Monitor.paused` | `BOOLEAN` | `NOT NULL` | Default `false`. |
| `Monitor.nextCheckAt` | `TIMESTAMPTZ` | `NOT NULL` | Indexed for `FOR UPDATE SKIP LOCKED` leasing. |
| `Monitor.leaseUntil` | `TIMESTAMPTZ` | `NULL` | Worker lease lock expiry (`now() + 30s`) preventing duplicate concurrent probes. |

### 2.5 `CheckResult` (`check_results` — 48h retention) & `CheckRollup` (`check_rollups` — hourly summary)
| Field (`Entity.field`) | Type | Nullability | Constraints & Validation Rules |
| :--- | :--- | :--- | :--- |
| `CheckResult.id` | `BIGSERIAL` | `NOT NULL` | Primary key. |
| `CheckResult.monitorId` | `UUID` | `NOT NULL` | FK -> `monitors.id` (`ON DELETE CASCADE`), indexed with `checked_at DESC`. |
| `CheckResult.statusCode` | `INTEGER` | `NULL` | Range `100..599` when HTTP response received; `NULL` on network/SSRF error. |
| `CheckResult.latencyMs` | `INTEGER` | `NOT NULL` | Range `0..15000`. |
| `CheckResult.outcome` | `VARCHAR(24)` | `NOT NULL` | Enum: `SUCCESS`, `DEGRADED_LATENCY`, `HTTP_ERROR`, `TIMEOUT`, `NETWORK_ERROR`, `SSRF_BLOCKED`, `BODY_TOO_LARGE`. |
| `CheckResult.driftSeverity` | `VARCHAR(16)` | `NOT NULL` | Enum: `NONE`, `LEARNING`, `INFO`, `WARNING`, `BREAKING`. |
| `CheckResult.errorCode` | `VARCHAR(64)` | `NULL` | Short deterministic error code, max `64` chars (no raw payload bodies). |
| `CheckResult.checkedAt` | `TIMESTAMPTZ` | `NOT NULL` | Indexed for 48-hour retention purge (`FR-014`). |
| `CheckRollup.bucketHour` | `TIMESTAMPTZ` | `NOT NULL` | Truncated UTC hour; composite unique `(monitor_id, bucket_hour)`. |
| `CheckRollup.totalChecks` | `INTEGER` | `NOT NULL` | `>= 1`. |
| `CheckRollup.successChecks` | `INTEGER` | `NOT NULL` | `0 <= successChecks <= totalChecks`. |
| `CheckRollup.p95LatencyMs` | `INTEGER` | `NOT NULL` | `>= 0`. |

### 2.6 `SchemaBaseline` (`schema_baselines` table)
| Field (`Entity.field`) | Type | Nullability | Constraints & Validation Rules |
| :--- | :--- | :--- | :--- |
| `SchemaBaseline.id` | `UUID` | `NOT NULL` | Primary key. |
| `SchemaBaseline.monitorId` | `UUID` | `NOT NULL` | FK -> `monitors.id` (`ON DELETE CASCADE`). |
| `SchemaBaseline.version` | `INTEGER` | `NOT NULL` | Monotonically increasing per monitor (`>= 1`), unique `(monitor_id, version)`. |
| `SchemaBaseline.sampleCount` | `INTEGER` | `NOT NULL` | Range `1..5`; baseline locks active once `sampleCount = 5` (`FR-007`). |
| `SchemaBaseline.schemaAst` | `JSONB` | `NOT NULL` | Value-free structural AST (`path`, `nodeKind` enum `OBJECT|ARRAY|PRIMITIVE|MAP|ARRAY_UNKNOWN`, `primitiveTypes`, `presenceRatio` `0.0..1.0`). Zero literal payload values allowed. |
| `SchemaBaseline.fingerprintSha256` | `CHAR(64)` | `NOT NULL` | Deterministic SHA-256 hex digest of canonicalized `schemaAst`. |
| `SchemaBaseline.active` | `BOOLEAN` | `NOT NULL` | Partial unique index ensuring at most `1` `active = true` row per `monitor_id`. |

### 2.7 `Incident` (`incidents` table) & `IncidentMemory` (`incident_memories` table)
| Field (`Entity.field`) | Type | Nullability | Constraints & Validation Rules |
| :--- | :--- | :--- | :--- |
| `Incident.id` | `UUID` | `NOT NULL` | Primary key. |
| `Incident.monitorId` | `UUID` | `NOT NULL` | FK -> `monitors.id` (`ON DELETE CASCADE`). |
| `Incident.userId` | `UUID` | `NOT NULL` | FK -> `users.id` (`ON DELETE CASCADE`), indexed for tenant isolation. |
| `Incident.kind` | `VARCHAR(24)` | `NOT NULL` | Enum: `DOWNTIME`, `SCHEMA_DRIFT`, `SSL_EXPIRY`. |
| `Incident.severity` | `VARCHAR(16)` | `NOT NULL` | Enum: `INFO`, `WARNING`, `BREAKING`, `CRITICAL`. |
| `Incident.status` | `VARCHAR(16)` | `NOT NULL` | Enum: `OPEN`, `ACKNOWLEDGED`, `RESOLVED`. |
| `Incident.summary` | `VARCHAR(280)` | `NOT NULL` | Human-readable deterministic headline, `length 5..280`. |
| `Incident.structuralDiff` | `JSONB` | `NULL` | Populated for `SCHEMA_DRIFT`: array of `{path, changeType, expectedType, actualType, severity}` items + `diffFingerprint` (`CHAR(64)`). |
| `Incident.candidateSchemaAst` | `JSONB` | `NULL` | Value-free candidate AST used when user clicks **Accept New Baseline** (`FR-009`). |
| `Incident.aiExplanation` | `JSONB` | `NULL` | Structured grounded Gemini output: `{summary, probableImpact, recommendedChecks, evidenceCitations}` (`FR-015`). |
| `Incident.resolutionNote` | `VARCHAR(2000)` | `NULL` | Owner's resolution note (`max 2000` chars) embedded into `IncidentMemory` on resolve (`FR-016`). |
| `IncidentMemory.id` | `UUID` | `NOT NULL` | Primary key. |
| `IncidentMemory.incidentId` | `UUID` | `NOT NULL` | `UNIQUE` FK -> `incidents.id` (`ON DELETE CASCADE`). |
| `IncidentMemory.userId` | `UUID` | `NOT NULL` | FK -> `users.id` (`ON DELETE CASCADE`), mandatory SQL tenant filter. |
| `IncidentMemory.memoryText` | `VARCHAR(3000)` | `NOT NULL` | Normalized summary + structural diff paths + `resolutionNote`, `length 10..3000`. |
| `IncidentMemory.embedding` | `vector(768)` | `NOT NULL` | Fixed `768`-dimension float vector (`gemini-embedding-001`), HNSW indexed with `vector_cosine_ops`. |

### 2.8 `AlertChannel` (`alert_channels`), `AlertDelivery` (`alert_deliveries`), `AiUsageLog` (`ai_usage_logs`) & `ChaosState`
| Field (`Entity.field`) | Type | Nullability | Constraints & Validation Rules |
| :--- | :--- | :--- | :--- |
| `AlertChannel.id` | `UUID` | `NOT NULL` | Primary key. |
| `AlertChannel.userId` | `UUID` | `NOT NULL` | FK -> `users.id` (`ON DELETE CASCADE`). |
| `AlertChannel.channelType` | `VARCHAR(16)` | `NOT NULL` | Enum: `RESEND_EMAIL`, `WEBHOOK`. |
| `AlertChannel.destination` | `VARCHAR(512)` | `NOT NULL` | Valid email (`<= 254` chars) for `RESEND_EMAIL` or SSRF-safe `https://` URL (`<= 512` chars) for `WEBHOOK`. |
| `AlertChannel.cooldownMinutes` | `INTEGER` | `NOT NULL` | Default `15`, range `5..1440` (`FR-011`). |
| `AlertChannel.enabled` | `BOOLEAN` | `NOT NULL` | Default `true`. |
| `AlertDelivery.deliveryStatus` | `VARCHAR(20)` | `NOT NULL` | Enum: `SENT`, `SUPPRESSED_COOLDOWN`, `FAILED`, `CIRCUIT_OPEN`. |
| `AiUsageLog.operationType` | `VARCHAR(24)` | `NOT NULL` | Enum: `DRIFT_EXPLAIN`, `INCIDENT_EMBED`, `SIMILARITY_QUERY`. |
| `AiUsageLog.modelName` | `VARCHAR(64)` | `NOT NULL` | e.g., `gemini-4-hydrogen`, `gemini-3.5-flash-lite`, `gemini-embedding-001`. |
| `AiUsageLog.promptTokens` | `INTEGER` | `NOT NULL` | `>= 0`. |
| `AiUsageLog.completionTokens` | `INTEGER` | `NOT NULL` | `>= 0`. |
| `AiUsageLog.latencyMs` | `INTEGER` | `NOT NULL` | `>= 0`. |
| `AiUsageLog.cacheHit` | `BOOLEAN` | `NOT NULL` | `true` when identical `diffFingerprint` explanation served from cache (`0` external tokens). |
| `AiUsageLog.estimatedCostUsd` | `NUMERIC(10,6)` | `NOT NULL` | `>= 0.000000` (`FR-017`). |
| `ChaosState.mode` | `VARCHAR(24)` | `NOT NULL` | In-memory/atomic runtime state enum: `HEALTHY_JSON`, `HTTP_500`, `LATENCY_3S`, `SCHEMA_BREAK_MISSING_FIELD`, `SCHEMA_BREAK_TYPE_FLIP`, `NON_JSON_HTML` (`FR-012`). |

---

## 3. Deterministic State Transitions

### 3.1 Anti-Flapping Monitor Health State Machine (`FR-006`)
- `PENDING` -> (`2xx` & latency `< degradedLatencyMs`) -> `UP` (`consecutiveFailures = 0`)
- `UP` or `RECOVERED` -> (1st failure or latency `>= degradedLatencyMs`) -> `DEGRADED` (`consecutiveFailures = 1`; triggers confirmation retry without sending downtime email yet)
- `DEGRADED` -> (`consecutiveFailures >= 3`) -> `CONFIRMED_DOWN` (opens `DOWNTIME` `Incident`, emits `pulseguard.state.alerts`)
- `DEGRADED` -> (next check `2xx` healthy) -> `UP` (`consecutiveFailures = 0`, zero false alarm)
- `CONFIRMED_DOWN` -> (`2xx` healthy) -> `RECOVERED` (`consecutiveFailures = 0`, resolves open `DOWNTIME` `Incident`, emits recovery notification) -> next healthy check -> `UP`
- Any state -> (user pauses monitor) -> `PAUSED`

### 3.2 Schema Baseline & Drift Lifecycle (`FR-007`–`FR-009`)
- Samples `1..4` (`2xx` JSON): `driftSeverity = LEARNING`, merge paths & update `presenceRatio` counts.
- Sample `5` (`2xx` JSON): `SchemaBaseline.active = true` locked (`version = 1`).
- Sample `6+` (`2xx`): Compare structural AST against active `SchemaBaseline`:
  - Identical structure -> `NONE`
  - Only new field(s) added or optional field (`presenceRatio < 1.0`) omitted -> `INFO`
  - Nullable flip on `1.0` field or numeric widening (`INTEGER -> NUMBER`) -> `WARNING`
  - Required field (`presenceRatio == 1.0`) omitted, incompatible type flip (`NUMBER -> STRING/OBJECT`), or non-JSON body -> `BREAKING` (opens `SCHEMA_DRIFT` `Incident` + emits `pulseguard.drift.events`)
- Owner invokes **Accept New Baseline**: Archives current `active` baseline (`active = false`), inserts `version + 1` (`active = true`, `sampleCount = 5`) from `Incident.candidateSchemaAst`, and marks incident `RESOLVED`.
