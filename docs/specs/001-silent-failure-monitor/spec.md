# Feature Specification: PulseGuard — Silent Failure Detection & Keep-Alive Uptime Monitor

**Feature Branch**: `001-silent-failure-monitor`

**Created**: 2026-12-12

**Status**: Approved Baseline

**Input**: User description: "Personal and portfolio-grade API & website monitoring platform that catches silent structural JSON breaks inside 200 OK responses, supports 10-minute Keep-Alive pinging for personal deployed web apps, sends low-noise personal downtime/drift alerts via email and webhooks, includes a built-in Chaos Simulator for live demos, and provides grounded AI drift explanations with past-incident memory and AI usage/cost tracking."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Register Monitors, Keep-Alive Pings & Verified Uptime Tracking (Priority: P1)

As an owner monitoring personal websites and external API dependencies, I want to register authenticated or public endpoints (including a 10-minute Keep-Alive preset for free-tier deployments) and have the system check their reachability, latency, and TLS certificate expiry while filtering out single-request network glitches.

**Why this priority**: Without reliable, SSRF-safe endpoint checking, anti-flapping state tracking, and the 10-minute Keep-Alive schedule, no downstream drift analysis, alerting, or dashboard visualization can exist.

**Independent Test**: Register a healthy target URL (and a 10-minute Keep-Alive target), execute scheduled checks, inject transient single-check failures versus sustained failures, and confirm that single glitches move to `DEGRADED` without false outage records while sustained failures transition to `CONFIRMED_DOWN` and recover cleanly to `UP`.

**Acceptance Scenarios**:

1. **Given** an authenticated owner, **When** they create a monitor with a valid public HTTPS/HTTP URL, optional custom secret headers, latency thresholds, or the **10-Minute Keep-Alive** preset (`600` seconds), **Then** the monitor is saved with secret headers masked in all read responses and scheduled for periodic checks.
2. **Given** a user attempts to register a monitor targeting a private network address, loopback host, or cloud metadata address (directly or via domain resolution), **When** validation or check execution runs, **Then** the request is blocked and recorded as a blocked unsafe target without sending any network packet to the restricted address.
3. **Given** a monitor in `UP` state, **When** a single check times out or returns `5xx`, **Then** the monitor transitions to `DEGRADED` and triggers confirmation retries before opening a `CONFIRMED_DOWN` incident, preventing single-glitch false alarms.
4. **Given** an HTTPS monitor, **When** a check succeeds, **Then** the remaining days until TLS certificate expiration are recorded and flagged when approaching expiry (at or below 14 days).

---

### User Story 2 - Zero-Config Silent Failure & Response Schema Drift Detection (Priority: P1)

As a developer relying on external or personal JSON APIs, I want the monitor to automatically learn the structural shape of healthy `2xx` JSON responses—without storing sensitive field values—and classify structural changes (`INFO`, `WARNING`, `BREAKING`) even when the HTTP status remains `200 OK`.

**Why this priority**: This is PulseGuard's core identity and primary product differentiator (*"catching `200 OK` lies"*).

**Independent Test**: Point a monitor at an endpoint returning 5 healthy `200 OK` JSON samples to establish an automatic baseline, then omit a required field or flip a field's data type while still returning `200 OK`, and confirm a `BREAKING` silent-failure incident is opened with an exact structural diff and can be resolved via "Accept New Baseline" when intentional.

**Acceptance Scenarios**:

1. **Given** a newly created JSON monitor, **When** it receives 5 consecutive `2xx` valid JSON responses, **Then** the system establishes a value-free baseline structure recording field paths, data types, and field presence ratios while discarding all raw data values.
2. **Given** an established JSON baseline where a field appeared in 100% of baseline samples, **When** a subsequent `200 OK` response omits that field, changes its incompatible type (e.g., number to object/string), or returns HTML/plain-text instead of JSON, **Then** the system records a `BREAKING` schema drift incident with the exact before/after structural diff.
3. **Given** an established JSON baseline, **When** a `200 OK` response returns an empty list (`[]`) or adds a brand-new field without removing required fields, **Then** the system does NOT raise a false `BREAKING` alert (recording `INFO` for new fields and tolerating empty arrays).
4. **Given** an active schema drift incident caused by an intentional API update, **When** the owner selects **Accept New Baseline**, **Then** the baseline updates to the new structure and subsequent matching responses evaluate as healthy.

---

### User Story 3 - Low-Noise Personal Email/Webhook Alerts & Chaos Simulator (Priority: P2)

As a side-project owner and portfolio presenter, I want to receive deduplicated personal email and webhook notifications when a monitor enters `CONFIRMED_DOWN` or `BREAKING` schema drift—and have a built-in controllable Chaos target endpoint so I can trigger and verify real outages and silent schema breaks on demand during demos.

**Why this priority**: Monitoring without notifications fails personal operational use, and monitoring without a controllable failure target cannot be reliably demonstrated live in interviews.

**Independent Test**: Configure an email/webhook alert channel on a monitor watching the built-in Chaos endpoint, toggle "Drop Required Field" or "Force HTTP 500" on the Chaos Simulator, and verify that exactly one alert is delivered within the configured cooldown window even across multiple failing check cycles.

**Acceptance Scenarios**:

1. **Given** a monitor with active email and/or webhook alert channels, **When** the monitor transitions into `CONFIRMED_DOWN` or detects `BREAKING` schema drift, **Then** an alert containing monitor name, failure reason, timestamp, and structural diff summary is sent once and suppressed for subsequent identical failures during the cooldown period (default 15 minutes).
2. **Given** an external notification provider is temporarily unreachable or slow, **When** alert delivery fails repeatedly, **Then** failure isolation trips open so check processing continues without stalling other monitors, and the delivery failure status is recorded on the incident log.
3. **Given** the built-in Chaos Simulator panel, **When** the owner switches the simulator mode between *Healthy JSON*, *HTTP 500 Outage*, *High Latency (3s)*, and *Silent Schema Break (200 OK with missing/mutated field)*, **Then** the Chaos endpoint immediately serves that exact behavior to incoming monitor probes.

---

### User Story 4 - Live Operational Dashboard & Side-Project Scheduler Control (Priority: P2)

As the platform owner, I want a clean web dashboard showing monitor health, latency trends, SSL expiry countdowns, structural schema diffs, and a global scheduler Pause/Resume switch so I can inspect incidents visually and pause background polling whenever I am not actively running my side project.

**Why this priority**: Gives the owner and reviewers immediate visual proof of uptime, silent failures, and quota-safe side-project control.

**Independent Test**: Sign in to the web dashboard, create a monitor using the 10-Minute Keep-Alive preset, view live status updates and an incident's side-by-side structural diff, and toggle the global scheduler to `PAUSED` confirming zero new background probes run until resumed.

**Acceptance Scenarios**:

1. **Given** an unauthenticated visitor, **When** they attempt to open any protected dashboard view, **Then** they are redirected to sign in, and upon signing in their session stays active seamlessly across short token expirations.
2. **Given** an authenticated owner on the dashboard, **When** monitors change state or record schema drift, **Then** summary counts, status badges, latency history, and structural before/after diffs update automatically without manual page reloads.
3. **Given** the owner wants to conserve cloud compute and command quotas while away, **When** they switch the global **Background Scheduler** toggle to `PAUSED`, **Then** automatic periodic probing halts immediately while manual "Check Now" probes and dashboard browsing remain available.

---

### User Story 5 - Grounded AI Drift Explainer, Incident Memory & Cost Visibility (Priority: P3)

As a developer investigating an API break, I want an optional AI assistant that explains the exact structural diff and timeline in plain language, surfaces similar past resolved incidents from my own history, and logs token count, response latency, and estimated cost for every AI call.

**Why this priority**: Turns raw structural diffs into actionable impact explanations and institutional memory while keeping core monitoring 100% deterministic when AI is disabled.

**Independent Test**: Trigger a `BREAKING` schema drift incident, resolve a similar past incident with a resolution note, request or view the AI analysis on a new matching incident, and verify that the explanation cites exact diff paths, retrieves the prior resolved incident, and records prompt/completion tokens, latency, and estimated cost in the AI observability view.

**Acceptance Scenarios**:

1. **Given** a `BREAKING` or `WARNING` drift incident and a configured AI key, **When** AI analysis runs, **Then** it produces a structured explanation citing the exact changed field paths and check timestamps without inventing unrecorded server internals.
2. **Given** previously resolved incidents with owner resolution notes, **When** a new incident with similar failure/drift characteristics occurs, **Then** the top matching past incidents and their resolution notes are displayed alongside the new incident.
3. **Given** every AI explanation or similarity embedding request, **When** the call completes (or hits a cached analysis for an identical diff fingerprint), **Then** token usage, latency, cache-hit status, and estimated USD cost are recorded and visible in the AI Usage panel.
4. **Given** no AI key is configured (or the AI quota is temporarily exhausted), **When** an outage or schema drift occurs, **Then** all deterministic monitoring, diffing, and email/webhook alerting continue uninterrupted and the UI displays a clear "AI Analysis Disabled / Unavailable" state.

---

### Edge Cases

- **Empty Arrays & Optional Fields**: When a healthy JSON endpoint returns `"items": []` on one check and `"items": [{"id": 1}]` on the next, empty arrays MUST NOT trigger `BREAKING` drift; fields present in `< 100%` of baseline samples are treated as optional (`INFO` when absent).
- **Dynamic Map Keys**: JSON objects using dynamic IDs/timestamps as keys (e.g., `> 50` unique child keys under one parent) collapse into a generic dynamic-map node so baseline schemas do not grow unboundedly.
- **`200 OK` HTML / Maintenance Page**: When an endpoint with an established JSON baseline returns `200 OK` with an HTML login/error/Cloudflare page or malformed JSON, the engine MUST classify it as `BREAKING` silent failure (`NON_JSON_RESPONSE`).
- **DNS Rebinding & Redirect Traps**: A domain resolving to a private/loopback/metadata IP or returning a `301/302` redirect to an internal address MUST be blocked at connection time without following unsafe redirects.
- **Oversized Responses**: Target APIs returning multi-megabyte payloads MUST be truncated/aborted cleanly at the `1 MB` safety ceiling with an explicit check error rather than exhausting server memory.
- **Duplicate Alert Storms**: If an endpoint stays broken for 6 hours, cooldown locking MUST prevent sending hundreds of emails, sending one initial alert (and one recovery notification once `RECOVERED`).

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST allow users to register, sign in, refresh expired sessions, and sign out so each user can only view and manage their own monitors, incidents, and alert channels.
- **FR-002**: System MUST allow users to create, update, pause, resume, manually trigger ("Check Now"), and delete HTTP/HTTPS monitors specifying URL, HTTP method (`GET` or `POST`), optional request body, custom headers, check interval (`30s` minimum up to `86400s`), degraded latency threshold, timeout, and an optional **10-Minute Keep-Alive** preset (`600s`).
- **FR-003**: System MUST encrypt sensitive custom monitor headers at rest and mask their values in all UI views, API responses, and system logs.
- **FR-004**: System MUST validate every target monitor URL at creation time and at network resolution time to block loopback, private network, link-local/cloud-metadata, and unsafe redirect targets, and cap response payload reads at `1 MB`.
- **FR-005**: System MUST execute due monitor checks concurrently without duplicate simultaneous execution across workers and record HTTP status, total latency, TLS certificate days remaining (for HTTPS), and check outcome.
- **FR-006**: System MUST implement a 4-state anti-flapping lifecycle (`UP`, `DEGRADED`, `CONFIRMED_DOWN`, `RECOVERED`) requiring confirmation retries before opening a downtime incident.
- **FR-007**: System MUST automatically infer a value-free structural JSON baseline after `5` consecutive healthy `2xx` JSON responses, storing only field paths, data types, container kinds, and field presence ratios while discarding all raw field values.
- **FR-008**: System MUST compare subsequent `2xx` responses against the active baseline and classify drift into `NONE`, `INFO` (new optional field or omitted optional field), `WARNING` (nullable flip or non-breaking type widening), or `BREAKING` (missing required field, incompatible type change, or unexpected non-JSON body).
- **FR-009**: Users MUST be able to inspect a before-versus-after structural diff for any drift event and explicitly **Accept New Baseline** when an API change is intentional.
- **FR-010**: System MUST allow users to configure personal email notifications and webhook notifications per user/monitor and dispatch alerts on `CONFIRMED_DOWN`, `BREAKING` schema drift, TLS expiry warning (`<= 14` days), and `RECOVERED` transitions.
- **FR-011**: System MUST enforce per-monitor alert deduplication cooldowns (default `15` minutes) and isolate failing external notification providers so notification outages never block check execution.
- **FR-012**: System MUST include a built-in controllable **Chaos Simulator** target capable of toggling between healthy JSON, HTTP `500` failure, `3-second` artificial latency, and `200 OK` breaking schema mutation on demand.
- **FR-013**: System MUST provide a global **Scheduler Pause/Resume** control allowing the owner to halt background periodic polling during idle side-project periods while keeping manual "Check Now" and UI access functional.
- **FR-014**: System MUST aggregate historical check results into periodic uptime/latency rollups and purge raw individual check rows older than `48` hours while preserving incident and drift records.
- **FR-015**: When an AI provider credential is configured, System MUST generate structured, evidence-cited drift/incident explanations strictly from recorded structural diffs and check timelines, caching identical diff explanations to avoid redundant calls.
- **FR-016**: Users MUST be able to save resolution notes when resolving an incident, and (when AI is configured) System MUST retrieve and display up to `3` semantically similar past resolved incidents for newly opened incidents.
- **FR-017**: System MUST log and display AI usage metrics (model identifier, input tokens, output tokens, latency, cache-hit flag, and estimated USD cost) for every AI explanation and embedding operation.
- **FR-018**: System MUST gracefully degrade when AI credentials are unconfigured or unavailable, keeping all uptime checking, schema drift detection, Chaos testing, and email/webhook alerting 100% operational.
- **FR-019**: System MUST expose operational health and bounded-cardinality telemetry metrics (check throughput, check latency percentiles, scheduler lag, drift counts by severity, alert delivery outcomes) for external observability dashboards.
- **FR-020**: System MUST enforce per-user monitor count limits (default `25` monitors) and API request rate limits to prevent accidental quota exhaustion or abuse against external targets.

### Key Entities

- **User**: Authenticated owner account managing monitors, alert channels, scheduler settings, and incidents.
- **RefreshSession**: Rotating session credential enabling seamless dashboard re-authentication with revocation support.
- **Monitor**: Monitored HTTP/HTTPS target definition including URL, method, encrypted headers, interval (including 10-Minute Keep-Alive preset), latency thresholds, current health state, TLS expiry days, and scheduling lease timestamps.
- **CheckResult / CheckRollup**: Short-retention (`48h`) individual probe outcomes and long-retention hourly uptime/latency summaries.
- **SchemaBaseline**: Active and historical value-free structural JSON fingerprints (`version`, sample count, path-to-type/presence tree) for a monitor.
- **Incident**: Lifecycle record of a `CONFIRMED_DOWN` outage, `BREAKING`/`WARNING` schema drift, or `SSL_EXPIRY` event, including structural diff payload, status (`OPEN`, `ACKNOWLEDGED`, `RESOLVED`), resolution notes, and optional AI explanation.
- **IncidentMemory**: Semantic similarity record linking a resolved incident's structural signature and resolution summary for future incident retrieval.
- **AlertChannel & AlertDelivery**: User-configured notification destinations (Personal Email, Webhook) and audited delivery attempts with cooldown tracking.
- **AiUsageLog**: Recorded token counts, latency, cache-hit flag, and estimated USD cost per AI request.
- **ChaosState**: Current active fault-injection mode of the built-in demo target endpoint.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: An owner can register an account, create both a standard API monitor and a 10-Minute Keep-Alive monitor, and run an immediate manual health check in under `2` minutes.
- **SC-002**: When a monitored JSON endpoint removes a required field or mutates its data type while still returning `200 OK`, the platform detects, classifies (`BREAKING`), and records the exact structural field diff on the very next check cycle (`100%` deterministic detection on established baselines).
- **SC-003**: Across `100` consecutive healthy responses containing optional fields (`< 100%` baseline presence) or empty lists (`[]`), the platform generates `0` false `BREAKING` drift incidents.
- **SC-004**: `100%` of monitor creation or execution attempts targeting loopback, private network, or cloud-metadata addresses are blocked before any outbound request reaches the restricted address, and `0` raw response field values or plaintext auth headers are ever persisted or logged.
- **SC-005**: During a continuous `60-minute` simulated outage on a monitor checked every `60` seconds with a `15-minute` alert cooldown, the owner receives at most `4` failure notifications (never `60` duplicate spam emails).
- **SC-006**: Using the built-in Chaos Simulator during a live demonstration, an operator can trigger a `200 OK` silent schema break and observe the updated dashboard incident, structural diff, and (when enabled) cited AI explanation within `15` seconds of running a check.
- **SC-007**: When the global Background Scheduler is switched to `PAUSED`, automated background probe volume drops to `0` checks per minute within `10` seconds, protecting personal free-tier quotas while idle.
- **SC-008**: When AI credentials are unset or unreachable, `100%` of core uptime checks, schema drift classifications, dashboard views, and email/webhook alerts continue functioning without unhandled errors.

## Assumptions

- PulseGuard is operated primarily as a personal side-project and live portfolio showcase (monitoring up to `25` personal websites and third-party APIs per account, with idle scheduler pausing when not in active use) rather than a multi-region commercial SaaS billing external customers in `v1`.
- Personal email notifications in `v1` target the owner's verified personal inbox (or a verified custom domain if configured later), keeping daily email volume well below `100` emails/day.
- Monitored JSON payloads fit within a `1 MB` response size ceiling; streaming binary or multi-megabyte file download endpoints are evaluated only for reachability/status or rejected cleanly above the size cap.
- Public Status Pages, Embeddable SVG Uptime Badges, and custom IDE MCP Server exposure are intentionally deferred to `v1.5` so the `v1` Silent Failure & Keep-Alive core ships complete and thoroughly verified.
