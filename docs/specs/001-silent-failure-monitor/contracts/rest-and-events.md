# Interface Contracts: REST API & Kafka Event Schemas (`PulseGuard v1`)

> **Conventions:**
> - Base path: `/api/v1`
> - Success envelope: Direct typed JSON DTOs (`200 OK`, `201 Created`, `204 No Content`).
> - Error envelope: **RFC 7807 `application/problem+json`** (`ProblemDetail` with `type`, `title`, `status`, `detail`, `instance`, `errorCode`, `fieldErrors`).
> - Auth: `Authorization: Bearer <accessToken>` (15m TTL) on all endpoints except `/api/v1/auth/*` and `/api/v1/chaos/target`.

---

## 1. Authentication & Scheduler Control Endpoints

| Method | Path | Request Body / Params | Response (`2xx`) | Purpose |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/register` | `{email, password, displayName}` | `201` `{accessToken, refreshToken, expiresInSeconds, user}` | Register owner account (`FR-001`). |
| `POST` | `/api/v1/auth/login` | `{email, password}` | `200` `{accessToken, refreshToken, expiresInSeconds, user}` | Issue Nimbus JWT + rotating refresh token. |
| `POST` | `/api/v1/auth/refresh` | `{refreshToken}` | `200` `{accessToken, refreshToken, expiresInSeconds}` | Rotate refresh token; revoke session family on reuse. |
| `POST` | `/api/v1/auth/logout` | `{refreshToken}` | `204` | Revoke refresh session. |
| `GET` | `/api/v1/scheduler/status` | — | `200` `{schedulerEnabled, activeMonitors, updatedAt}` | Read side-project scheduler toggle (`FR-013`). |
| `PUT` | `/api/v1/scheduler/status` | `{schedulerEnabled: boolean}` | `200` `{schedulerEnabled, updatedAt}` | Pause/resume periodic background polling (`FR-013`). |

---

## 2. Monitor, Check & Schema Drift Endpoints

| Method | Path | Request Body / Params | Response (`2xx`) | Purpose |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/monitors` | `?state=&presetMode=` | `200` `MonitorSummaryDto[]` (cached `15s` in Redis on repeat reads) | List user's monitors with health, latency, SSL days, drift badge. |
| `POST` | `/api/v1/monitors` | `CreateMonitorRequest` (`name`, `targetUrl`, `httpMethod`, `requestBody?`, `headers?`, `presetMode`, `intervalSeconds?`, `degradedLatencyMs`, `timeoutMs`, `driftDetectionEnabled`) | `201` `MonitorDetailDto` (`headers` masked to key names only) | Create standard or **10-Minute Keep-Alive** (`presetMode: "KEEP_ALIVE_10M"`) monitor (`FR-002`–`FR-004`). |
| `GET` | `/api/v1/monitors/{id}` | — | `200` `MonitorDetailDto` (includes active `SchemaBaseline` summary & recent rollups) | Fetch single monitor details. |
| `PUT` | `/api/v1/monitors/{id}` | `UpdateMonitorRequest` | `200` `MonitorDetailDto` | Update config, pause/resume single monitor, or rotate headers. |
| `DELETE` | `/api/v1/monitors/{id}` | — | `204` | Delete monitor and cascade history. |
| `POST` | `/api/v1/monitors/{id}/check-now` | — | `200` `CheckExecutionDto` | Immediate manual probe (works even when global scheduler is paused). |
| `GET` | `/api/v1/monitors/{id}/checks` | `?limit=50` | `200` `CheckResultDto[]` | Recent 48h probe outcomes. |
| `GET` | `/api/v1/monitors/{id}/rollups` | `?hours=168` | `200` `CheckRollupDto[]` | Hourly uptime % and p95 latency trend (`FR-014`). |
| `POST` | `/api/v1/monitors/{id}/baseline/accept` | `{incidentId: UUID}` | `200` `SchemaBaselineDto` | Promote `candidateSchemaAst` to new active baseline (`FR-009`). |

---

## 3. Incidents, Alert Channels, AI & Chaos Simulator Endpoints

| Method | Path | Request Body / Params | Response (`2xx`) | Purpose |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/incidents` | `?status=OPEN&kind=` | `200` `IncidentSummaryDto[]` | List incidents with severity & drift summary. |
| `GET` | `/api/v1/incidents/{id}` | — | `200` `IncidentDetailDto` (includes `structuralDiff`, `aiExplanation`, `similarIncidents[]`, `deliveries[]`) | Inspect full incident, diff, AI analysis, and RAG matches (`FR-009`, `FR-015`, `FR-016`). |
| `POST` | `/api/v1/incidents/{id}/resolve` | `{resolutionNote?: string}` | `200` `IncidentDetailDto` | Resolve incident and embed `resolutionNote` into `pgvector` `IncidentMemory` (`FR-016`). |
| `POST` | `/api/v1/incidents/{id}/explain` | — | `200` `AiExplanationDto` | Trigger/re-run grounded Gemini explanation (`503 PROBLEM` with graceful code `AI_DISABLED` if key unset). |
| `GET` | `/api/v1/ai/usage` | `?days=30` | `200` `{totalTokens, cacheHitRate, estimatedCostUsd, logs: AiUsageLogDto[]}` | AI token/latency/cost observability (`FR-017`). |
| `GET` | `/api/v1/alert-channels` | — | `200` `AlertChannelDto[]` | List personal Resend Email & Webhook channels. |
| `POST` | `/api/v1/alert-channels` | `{channelType: "RESEND_EMAIL" \| "WEBHOOK", destination, cooldownMinutes}` | `201` `AlertChannelDto` | Register notification channel (`FR-010`). |
| `POST` | `/api/v1/alert-channels/{id}/test` | — | `200` `{deliveryStatus, message}` | Send test Resend email / webhook ping. |
| `DELETE` | `/api/v1/alert-channels/{id}` | — | `204` | Remove channel. |
| `GET` | `/api/v1/chaos/state` | — | `200` `{mode, targetEndpointUrl, updatedAt}` | Read current Chaos Simulator mode (`FR-012`). |
| `PUT` | `/api/v1/chaos/state` | `{mode}` | `200` `{mode, updatedAt}` | Switch Chaos Simulator fault mode live during demo (`FR-012`). |
| `GET` | `/api/v1/chaos/target` | *(Public local/demo target)* | Behavior varies by `ChaosState.mode` | Mock external payment/order JSON endpoint watched during demos. |

---

## 4. Aiven Kafka Event Contracts (Strictly 3 Topics Max)

All Kafka messages use Jackson 3 JSON serialization with `monitorId` (UUID string) as the Kafka partition key to preserve per-monitor event ordering across Aiven's 2 partitions.

1. **Topic 1: `pulseguard.check.results`** (Produced by Virtual-Thread Check Worker; consumed by State Machine Consumer, Rollup Writer, and Schema Drift Analyzer)
   ```json
   {
     "eventId": "uuid",
     "monitorId": "uuid",
     "userId": "uuid",
     "checkedAt": "2026-12-12T10:00:00Z",
     "statusCode": 200,
     "latencyMs": 142,
     "sslDaysRemaining": 68,
     "outcome": "SUCCESS",
     "errorCode": null,
     "inferredSampleAst": { "nodeKind": "OBJECT", "children": {} }
   }
   ```
   *(Security invariant: `inferredSampleAst` contains structural types ONLY — zero raw response values ever traverse Kafka.)*

2. **Topic 2: `pulseguard.state.alerts`** (Produced on `CONFIRMED_DOWN`, `RECOVERED`, or `SSL_EXPIRY`; consumed by Alert Dispatcher)
   ```json
   {
     "eventId": "uuid",
     "incidentId": "uuid",
     "monitorId": "uuid",
     "userId": "uuid",
     "monitorName": "Checkout Gateway API",
     "transition": "CONFIRMED_DOWN",
     "severity": "CRITICAL",
     "summary": "3 consecutive HTTP 500 responses (avg 412ms)",
     "occurredAt": "2026-12-12T10:01:30Z"
   }
   ```

3. **Topic 3: `pulseguard.drift.events`** (Produced on `WARNING` or `BREAKING` schema drift; consumed by Alert Dispatcher and optional Grounded AI Drift Explainer)
   ```json
   {
     "eventId": "uuid",
     "incidentId": "uuid",
     "monitorId": "uuid",
     "userId": "uuid",
     "monitorName": "Shipping Rates API",
     "driftSeverity": "BREAKING",
     "diffFingerprint": "64-hex-sha256",
     "changes": [
       {
         "path": "$.data.tracking_id",
         "changeType": "REQUIRED_FIELD_REMOVED",
         "expectedType": "STRING",
         "actualType": "MISSING",
         "severity": "BREAKING"
       }
     ],
     "occurredAt": "2026-12-12T10:02:00Z"
   }
   ```
