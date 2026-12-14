# PulseGuard v2 Roadmap & Production Hardening — Master Implementation Plan (LOCKED)

> **Status:** Plan Locked & Ready for Future Implementation (Planning-Only Stage — Zero Application Code Modified Yet)
> **For agentic workers:** REQUIRED SUB-SKILLS when coding begins: `gravitas`, `ponytail`, `test-driven-development`, and `subagent-driven-development` (or `/swarm` with disjoint `Owned Files`). Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Turn every verified requirement in [docs/future_plans.md](../future_plans.md) into a dependency-ordered, low-LOC (`<= 200` target / `250` hard ceiling), Swarm-safe roadmap split cleanly between **AI-Autonomous Implementation** and **Owner Manual Setup**, without regressing PulseGuard's `88/88` backend test baseline, Vite build, or cloud free-tier quotas.

**Architecture:** Decompose the roadmap into **4 independently shippable waves**:
- **Wave A (Zero-Blocker Core UX, Security & Phase-A Pitch Readiness):** Ships immediately with zero external accounts/credentials — Rich Resend HTML cards, Paired Frontend+Backend Multi-Endpoint Stack creation (`Solution A`), Per-User Interactive Chaos Studio, `[P0]` Auth Brute-Force / `BCrypt(12)` / Security Headers, Public Pitch Landing + Legal + Error Boundaries + Theme/Export + Consent-Gated GA4 SPA analytics.
- **Wave B (Secure AI Assistant + Hybrid BYOK, `HttpOnly` Refresh Cookies, Neon Pooler/Flyway Split & Conditional OAuth2 + Verify Email):** Flyway `V4` & `V5`, tenant-isolated dual-mode AI Assistant + encrypted BYOK Gemini key, first-party `HttpOnly` refresh cookie + `vercel.json` proxy rewrite, Active Sessions revoke UI, Neon `-pooler` vs direct Flyway split, and conditional Google/GitHub OAuth2 + `/verify-email` reminder gate.
- **Wave C (Grouped Dashboards & Collaborative Team Workspaces):** Flyway `V6` (`monitor_groups`, `workspaces`, `workspace_members`, `workspace_invites`, `workspace_activity_logs`) deferred until after Phase-A pitch validation so a 25+ file tenancy refactor never slows early deployment.
- **Wave D (External-Blocked 24/7 Hosting Ops & Opt-In AI-Opinion Backlog):** OCI/GCP/VPS production deployment runbook, Phase-C beginner quota caps, and all 7 AI-suggested ideas (kept strictly opt-in).

**Tech Stack (Locked to Verified Versions):** Java `21` (Virtual Threads), Spring Boot `4.2.0` (`spring-boot-starter-webmvc`, `spring-boot-starter-security`, `spring-boot-starter-security-oauth2-resource-server`, `spring-boot-starter-security-oauth2-client`), Spring Security `7.2.0`, Hibernate `7.4.15.Final` + `hibernate-vector`, Jackson `3.1.8` (`tools.jackson.databind.*`), Resilience4j `2.4.0`, Resend `4.33.0`, Google GenAI `2.6.0`, React `19.3.1`, Vite `8.4.2`, Tailwind `4.3.5`, React Router `8.5.4` (`"react-router"`), TanStack Query `5.108.7`, Zustand `5.1.0`, Zod `4.6.7`.

**Specs & References:** [docs/future_plans.md](../future_plans.md) · [.specify/memory/constitution.md](../../.specify/memory/constitution.md) · [docs/architecture/01-research-verification.md](../architecture/01-research-verification.md)

---

## 1. Locked Owner Decisions (Sumeet Sign-Off — 2026-12-14)

| # | Decision Topic | Locked Choice | Engineering Rationale & Safeguard |
| :--- | :--- | :--- | :--- |
| **Q1** | **Master Plan Location** | Saved permanently at `docs/roadmap/01-v2-master-plan.md` and indexed in `docs/README.md` | Keeps `docs/future_plans.md` untouched as raw requirements source while giving Antigravity & IntelliJ/Claude one locked execution blueprint. |
| **Q2** | **Autonomous vs Manual Split** | Strict separation between **AI-Autonomous Tasks** and **Owner Manual Tasks** (Section 4 below) | AI implements all backend/frontend code, migrations, config templates, and tests; Sumeet performs external console/credential/DNS/hosting actions only. |
| **Q3** | **Resend Sandbox & Email Verification** | Keep current Resend sandbox (`onboarding@resend.dev`) as-is for Phase A; `/verify-email` remains **soft/optional** (`PULSEGUARD_REQUIRE_VERIFIED_EMAIL=false`) until OAuth2/domain phase | **Mandatory Reminder Checkpoint embedded in Wave B (`Task B5`):** Google OAuth auto-verifies via `email_verified=true`, GitHub verifies via `/user/emails` (`primary && verified`), and when Sumeet wires OAuth2 manually, the agent MUST remind him whether to enforce `/verify-email` for email/password signups. |
| **Q4** | **`HttpOnly` Refresh Cookie (`[P0].1`)** | **Recommended Split Locked:** Keep working Bearer refresh untouched in Wave A; migrate to `HttpOnly; SameSite=Lax; Path=/api/v1/auth` cookie + in-memory `accessToken` in **Wave B (`Task B3`)** | Eliminates `localStorage` XSS token theft (`[P0].1`) while avoiding Safari/Brave third-party cookie drops via `frontend/vercel.json` first-party `/api/:path*` proxy rewrites + `Origin` CSRF validation (`PULSEGUARD_COOKIE_SECURE=false` on localhost, `true` in prod). |
| **Q5** | **AI Opinion Backlog (`Items 1–7`)** | Keep all 7 AI-suggested items strictly in **Wave D (Deferred / Opt-In)** | Prevents scope creep in Waves A–C (`/status/:slug`, AI Post-Mortems, `7d/30d/90d` charts, `30d/14d/7d` TLS alerts, Multi-region probes, Canary webhook, `SseEmitter`). |

---

## 2. Global Constraints & Gravitas Policy Record

```json
{
  "mode": "plan",
  "planning": "deep",
  "context_depth": "dependency",
  "verification_depth": "full-suite",
  "delegation": "conditional",
  "reason_codes": ["multi-subsystem-roadmap", "security-auth-changes", "flyway-migrations", "250-loc-ceiling"]
}
```

- **LOC Ceiling (Constitution Principle I):** Every file MUST target `<= 200` LOC and NEVER exceed `250` LOC. Recon verified 4 files already at/near the ceiling: `MonitorFormModal.tsx` (`250` LOC), `AppShell.tsx` (`246` LOC), `MonitorService.java` (`243` LOC), and `DriftExplainerService.java` (`227` LOC). **New logic MUST be extracted into sibling modules** (`MonitorBatchService`, `MonitorStackFields`, `EmailTemplateRenderer`, `AiAssistantService`, `UserApiKeyService`, `AuthRateLimitFilter`, `OfflineBanner`, `ThemeToggle`, `CookieConsentBanner`).
- **Zero Legacy Imports (Constitution Principle III):** Never use `com.fasterxml.jackson.*`, `spring-boot-starter-web`, `@MockBean`, `react-router-dom`, `HeadersConfigurer.permissionsPolicy(...)`, or deprecated `spring-boot-starter-oauth2-client`.
- **Cloud Budget & `D:` Storage Hygiene (Constitution Principle V):** Keep `MAVEN_USER_HOME=D:\software\Installed\.m2`, npm cache, and future Docker disks on `D:`; max `3` Aiven Kafka topics; zero steady-state Redis writes (`<= 500K/mo`); zero raw HTTP response values or decrypted secrets in DB/logs/AI prompts.
- **Explicit Owner Exclusions (`future_plans.md:330`):** Do **NOT** propose or implement Telegram alerts, WebSocket push alerts, Spring Boot 3.x downgrades, Redis Streams on Upstash, or Supabase Auth / Clerk.

### Evidence & Honesty Audit (Gravitas Invariant 6)
- **Verified Directly:** Read all `337` lines of `docs/future_plans.md`, `.specify/memory/constitution.md`, `backend/pom.xml`, `backend/src/main/resources/application.yaml`, `.env.example`, `frontend/package.json`, `frontend/index.html`, Flyway `V1`–`V3` SQL, and 21 backend/frontend source files. Verified live via `tavily_search` + `javap` bytecode inspection on `D:\software\Installed\.m2`:
  - `spring-boot-dependencies-4.2.0.pom`: `spring-boot-starter-security-oauth2-client` (non-deprecated) & `spring-boot-starter-security-oauth2-client-test`.
  - `spring-security-config-7.2.0.jar`: `HeadersConfigurer.permissionsPolicyHeader(...)` (fluent non-deprecated) vs deprecated `permissionsPolicy(...)`.
  - `google-genai-2.6.0.jar`: `GenerateContentConfig$Builder.systemInstruction(Content)` & `maxOutputTokens(Integer)`.
  - `resend-java-4.33.0.jar`: `CreateEmailOptions$Builder.addHeader(String, String)` & `headers(Map<String, String>)`.
  - Neon Docs (`neon.com/guides/spring-boot-flyway`), Vercel Rewrites Docs (`vercel.com/docs/rewrites#external-rewrites`), and OAuth2 Account Takeover Advisories (`GHSA-gc94-xqg8-v8r7`, `GHSA-7g4q-wmw6-7r36`).
- **Explicitly Not Checked / Unavailable:**
  1. `context7_context7` MCP tools (`resolve-library-id`, `query-docs`) are currently disabled in the host MCP session (`0` tools exposed); mitigated via `tavily_search` + installed `.m2` JAR `javap` inspection.
  2. `.env` was **not read** (strictly honoring Sumeet's boundary to check `.env.example` only).
  3. `mvnw test` was **not re-run** during this planning-only turn (baseline remains `88/88` passing tests from last verified run).
  4. Live Google/GitHub OAuth2 callbacks, custom Resend DNS, and OCI/GCP VM provisioning cannot be executed without owner accounts/credentials.

---

## 3. Review Focus — Top 6 Failure Modes Caught in Recon

1. **Per-User Chaos URL Blocked by `SsrfGuard` (`Feature 6`):** `SsrfGuard.java:101-105` rejects any local path not literally equal to `"/api/v1/chaos/target"`. Updating Chaos to `/api/v1/chaos/target/{userId}` MUST update both `SsrfGuard` (strict UUID regex `^/api/v1/chaos/target(/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})?$`, zero query/fragment/`..`) and `NimbusSecurityConfig` (`"/api/v1/chaos/target/*"`). *Pinned in Task A4 tests.*
2. **Deprecated Starter & Security DSL Methods (`Feature 8` & `[P0].5`):** Use `spring-boot-starter-security-oauth2-client` (NOT deprecated `spring-boot-starter-oauth2-client`) and `headers.permissionsPolicyHeader(...)` (NOT deprecated `permissionsPolicy(...)`). *Pinned in Tasks A6 & B5.*
3. **Cross-Origin `HttpOnly` Cookie Drop on Vercel -> External Backend (`[P0].1`):** Direct cross-origin calls from `*.vercel.app` to an external backend drop `SameSite=Lax` cookies (and Safari/Brave block `SameSite=None`). **Required safeguard:** `frontend/vercel.json` MUST define `/api/:path*` rewrite BEFORE the SPA `/(.*)` catch-all so `/api/v1/auth/*` remains first-party same-origin, backed by `Origin` header validation on cookie-bearing POSTs. *Pinned in Task B3 tests.*
4. **OAuth2 Email Account Takeover (`Feature 8` — `GHSA-gc94-xqg8-v8r7`, `GHSA-7g4q-wmw6-7r36`):** Resolve OAuth logins by immutable `(oauth_provider, oauth_subject)` FIRST (Google `sub`, GitHub `String.valueOf(id)` — never cast GitHub numeric `id` to `String`). Never auto-link by email unless **Google `email_verified == true`** OR **GitHub `/user/emails` (`user:email` scope) returns `primary == true && verified == true`**. *Pinned in Task B5 tests.*
5. **Neon `-pooler` Breaking Flyway Session Locks (`Problem 4`):** PgBouncer transaction pooling breaks Flyway session locks (`neon.com/guides/spring-boot-flyway`). Always configure `spring.flyway.url`, `spring.flyway.user`, and `spring.flyway.password` on the **direct** Neon endpoint (`NEON_DIRECT_JDBC_URL`) when `NEON_JDBC_URL` uses `-pooler`. *Pinned in Task B4.*
6. **AI Prompt Injection & BYOK Secret Leak (`Feature 7`):** Separate instructions via `GenerateContentConfig.builder().systemInstruction(...)`, wrap user-controlled fields as untrusted data blocks, enforce `SecurityActor.currentUserId(jwt)` ownership on every DB/`pgvector` lookup, and never log decrypted BYOK keys or exception messages containing keys. *Pinned in Task B2 tests.*

---

## 4. Owner (Manual) vs AI Agent (Autonomous) Execution Split

### A. Responsibility Matrix

| Wave / Capability | AI Agent (100% Autonomous Coding & Verification) | Sumeet (Manual External Action Required) |
| :--- | :--- | :--- |
| **Wave A (`A1–A8`)** — Rich HTML Email, Paired Stack Modal, Interactive Per-User Chaos, Auth Brute-Force + `BCrypt(12)` + Headers, Pitch Landing, Legal, `404`, ErrorBoundary, Theme, Export, GA4 Code | **100% Autonomous** (all Java/TS code, unit tests, `mvnw test`, `npm run build`, local browser E2E) | **None required to build & test locally.** *(Optional when pitching: paste GA4 `G-XXXXXXXXXX` into `VITE_GA_MEASUREMENT_ID`.)* |
| **Wave B1–B2** — Secure Tenant-Isolated AI Assistant + Encrypted BYOK Key + Move `AI usage` to `/settings` | **100% Autonomous** (Flyway `V4`, `UserApiKeyService`, `AiAssistantService`, `/assistant` & `/settings` UI, isolation tests) | None (uses existing `GOOGLE_API_KEY` + user-supplied BYOK key in UI). |
| **Wave B3** — `HttpOnly` Refresh Cookie + `Origin` CSRF + Active Sessions UI + `vercel.json` Rewrite | **100% Autonomous** (Backend cookies/sessions, Zustand/apiClient refactor, `vercel.json` template, unit & browser tests) | When deploying to Vercel, set the real backend hostname in `frontend/vercel.json` + set `PULSEGUARD_COOKIE_SECURE=true` in prod `.env`. |
| **Wave B4** — Neon `-pooler` / Direct Flyway Split + `/actuator/health/readiness` + Runbook | **100% Autonomous** (`application.yaml`, `.env.example`, startup/probe tests, backup/restore drill doc) | Copy `-pooler` URL (`NEON_JDBC_URL`) and direct URL (`NEON_DIRECT_JDBC_URL`) from Neon Console into prod `.env`. |
| **Wave B5** — Email Verify/Reset, SHA-256 Recovery Code & Conditional Google/GitHub OAuth2 | **100% Autonomous for Code & Mock Tests** (Flyway `V5`, `spring-boot-starter-security-oauth2-client`, `OAuth2SuccessHandler`, `/auth/callback`, `/verify-email`, `/reset-password`, mock OAuth tests; disabled safely when keys absent) | **Manual Console Setup when ready:** Create Google Cloud OAuth Client + Consent Screen, create GitHub OAuth App, paste Client IDs/Secrets into `.env` (`PULSEGUARD_OAUTH2_ENABLED=true`), and (if enabling public email verify/reset) verify custom domain DNS in Resend. |
| **Wave C (`C1–C3`)** — Monitor Groups (`Feature 1B`) & Collaborative Workspaces (`Feature 4`) | **100% Autonomous** (Flyway `V6`, RBAC `WorkspaceAccessService`, Git-style Activity Log, Switcher/Invites UI, multi-user tests) | None (testable locally with 2 accounts). |
| **Wave D (`D1–D3`)** — 24/7 Prod VM Hosting, Phase-C Quota Caps & Optional Backlog | AI writes `compose.prod.yaml`, Caddy/Nginx TLS config, JVM `-Xmx512m` flags, and any opted-in Wave D feature | **Manual Cloud Provisioning:** Create OCI Always Free (`2 OCPU / 12 GB ARM`, valid card) or GCP `e2-micro` or paid VPS (\$4–\$7/mo), attach domain DNS, upload `.env` + `certs/ca.pem`, and verify Google Search Console / Business Profile. |

### B. Manual Owner Playbook (Exact Checklist for Sumeet When Deploying / Enabling External Services)
1. **Always-On Backend Server (When moving off localhost):**
   - Pick **Oracle Cloud Always Free** (`VM.Standard.A1.Flex`, `2 OCPU / 12 GB RAM`, requires valid non-prepaid card; watch for ARM capacity & 7-day `<20%` CPU idle reclaim) OR **GCP `e2-micro`** (`1 GB RAM` US region + swap + `-Xmx512m`) OR a paid VPS (\$4–\$7/mo).
   - Open inbound TCP `80`/`443`, install Docker on the VM, copy your `.env` + `certs/ca.pem`, and run `docker compose -f compose.prod.yaml up -d`.
2. **Vercel Frontend & First-Party Cookie Proxy:**
   - Import `sumeetkl11/pulseguard` into Vercel (`Root Directory: frontend`), replace `<BACKEND_HOST>` in `frontend/vercel.json`, and set `PULSEGUARD_CORS_ORIGIN=https://<your-vercel-or-custom-domain>` + `PULSEGUARD_COOKIE_SECURE=true` on the backend.
3. **Google Analytics (`GA4`) & Google Search Console / Business:**
   - Create a GA4 Web Stream -> set `VITE_GA_MEASUREMENT_ID=G-XXXXXXXXXX` in Vercel env vars (analytics stays disabled until visitors accept cookies in the banner).
   - Submit `https://<domain>/sitemap.xml` in Google Search Console.
4. **Google & GitHub OAuth2 Credentials (When ready for Wave B5 live OAuth):**
   - **Google Cloud Console -> APIs & Services -> Credentials:** Configure OAuth Consent Screen linking your live `/privacy` and `/terms` URLs; create Web OAuth Client with redirect URI `https://<domain>/api/v1/auth/oauth2/callback/google` (or standard `/login/oauth2/code/google` proxied via Vercel); copy `GOOGLE_OAUTH_CLIENT_ID` & `GOOGLE_OAUTH_CLIENT_SECRET` into `.env`.
   - **GitHub -> Settings -> Developer Settings -> OAuth Apps:** Create OAuth App with callback URL matching backend; copy `GITHUB_OAUTH_CLIENT_ID` & `GITHUB_OAUTH_CLIENT_SECRET` into `.env` and set `PULSEGUARD_OAUTH2_ENABLED=true`.
   - **OAuth2 + Verify Email Reminder:** Right after wiring Google/GitHub OAuth2, review whether to keep email/password `/verify-email` optional or connect a Resend custom domain and turn `PULSEGUARD_REQUIRE_VERIFIED_EMAIL=true`.
5. **Resend Custom Domain DNS (Only when opening public user emails):**
   - Add your domain in `resend.com/domains`, paste the SPF/DKIM/DMARC DNS records into your domain registrar, wait for `Verified`, and update `RESEND_FROM_EMAIL=alerts@<your-domain>`.

---

## 5. Architecture & Wave Dependency Graph

```mermaid
flowchart TD
    subgraph WAVEA["Wave A: Zero-Blocker Core UX, [P0] Security & Phase-A Pitch (No Flyway Migration)"]
        A1["Task A1: Rich HTML Resend Card + List-Unsubscribe (Feature 5)"]
        A2["Task A2: MonitorBatchService POST /api/v1/monitors/batch (Feature 1A)"]
        A3["Task A3: Paired Frontend+Backend Modal UI (Feature 1A)"]
        A4["Task A4: Per-User Chaos Telemetry + SsrfGuard UUID Path (Feature 6)"]
        A5["Task A5: Interactive 3-Step Chaos Studio & Diff Preview UI (Feature 6)"]
        A6["Task A6: AuthRateLimitFilter + BCrypt(12) + Security Headers ([P0].2,3,5)"]
        A7["Task A7: Public Pitch Landing, Legal, ErrorBoundary, 404, Theme & Export ([P0].6,7,8)"]
        A8["Task A8: Consent-Gated GA4 SPA Analytics + SEO/OpenGraph (Problem 3)"]
    end
    WAVEA --> WAVEB
    subgraph WAVEB["Wave B: AI Assistant + BYOK, HttpOnly Cookie, Neon Split & OAuth2 (Flyway V4 & V5)"]
        B1["Task B1: Flyway V4 + Encrypted BYOK Gemini Key & Daily Quota (Feature 7)"]
        B2["Task B2: Tenant-Isolated Dual-Mode AI Assistant + Settings AI Usage (Feature 7)"]
        B3["Task B3: HttpOnly Refresh Cookie + Origin CSRF + vercel.json + Active Sessions ([P0].1, [P1].2)"]
        B4["Task B4: Neon -pooler / Direct Flyway Split + /actuator/health/readiness (Problem 4, [P0].9)"]
        B5["Task B5: Flyway V5 + Verify/Reset + Recovery Code + Conditional OAuth2 + Reminder Gate (Feature 8)"]
    end
    WAVEB --> WAVEC
    subgraph WAVEC["Wave C: Monitor Groups & Collaborative Workspaces (Flyway V6)"]
        C1["Task C1: Monitor Groups Rollup Cards (Feature 1B)"]
        C2["Task C2: Workspaces, RBAC Members & Git-Style Activity Log Backend (Feature 4)"]
        C3["Task C3: Workspace Switcher, Invites & Team Activity Feed UI (Feature 4)"]
    end
    WAVEC --> WAVED["Wave D: Manual 24/7 Hosting Ops, Phase-C Caps & Opt-In AI-Opinion Backlog"]
```

---

## 6. Wave-by-Wave Task Blueprints (Swarm-Ready, Disjoint File Ownership)

> **Parallel Swarm Rule (Constitution Principle VI):** Within each Wave, sequential foundation tasks (editing shared files `pom.xml`, `application.yaml`, `router.tsx`, or Flyway migrations) run first; feature tasks with disjoint `Owned Files` can run in parallel (`workspace: "share"`).

### Wave A: Zero-Blocker Core UX, `[P0]` Security & Phase-A Pitch Readiness

#### Task A1 — Branded HTML Email Alerts & `List-Unsubscribe` (`Feature 5` + `[P1].3`)
**Owned Files:**
- Create: `backend/src/main/java/com/pulseguard/alert/EmailTemplateRenderer.java`, `backend/src/test/java/com/pulseguard/alert/EmailTemplateRendererTest.java`
- Modify: `backend/src/main/java/com/pulseguard/alert/AlertDtos.java`, `backend/src/main/java/com/pulseguard/alert/ResendEmailClient.java`, `backend/src/main/java/com/pulseguard/alert/AlertConsumer.java`, `backend/src/test/java/com/pulseguard/alert/AlertCooldownAndCircuitTest.java`

**Interfaces:**
- Produces: `EmailTemplateRenderer.renderHtml(AlertPayload alert)` (`String`), `AlertPayload` enriched with optional `targetUrl`, `statusCode`, `latencyMs`, `driftLines`, `incidentUrl` (preserving backward-compatible 8-arg factory).
- Uses verified `resend-java:4.33.0`: `CreateEmailOptions.builder().addHeader("List-Unsubscribe", "<" + manageAlertsUrl + ">")`.

- [ ] **Step 1:** Write failing tests in `EmailTemplateRendererTest` asserting: (a) `<script>alert(1)</script>` in monitor name/summary is escaped to `&lt;script&gt;`, (b) `SCHEMA_DRIFT` renders JSON path rows (`$.data.tracking_id`), (c) `BREAKING`/`CRITICAL`/`INFO` render distinct badge colors + CTA link, (d) `ResendEmailClient` sets `List-Unsubscribe` header.
- [ ] **Step 2:** Run `.\mvnw.cmd -B test -Dtest=EmailTemplateRendererTest,AlertCooldownAndCircuitTest` -> verify RED.
- [ ] **Step 3:** Implement `EmailTemplateRenderer` (`<= 140` LOC inline-CSS Gmail-safe card), update `AlertDtos`, `ResendEmailClient`, and `AlertConsumer` (loading `targetUrl` from `MonitorRepository` when available).
- [ ] **Step 4:** Run `.\mvnw.cmd -B test -Dtest=EmailTemplateRendererTest,AlertCooldownAndCircuitTest` -> verify GREEN.

---

#### Task A2 — Batch Multi-Endpoint Monitor Creation Backend (`Feature 1, Solution A`)
**Owned Files:**
- Create: `backend/src/main/java/com/pulseguard/monitor/MonitorBatchService.java`, `backend/src/test/java/com/pulseguard/monitor/MonitorBatchServiceTest.java`
- Modify: `backend/src/main/java/com/pulseguard/monitor/MonitorDtos.java`, `backend/src/main/java/com/pulseguard/monitor/MonitorController.java`

**Interfaces:**
- Produces:
  - `MonitorDtos.BatchCreateMonitorsRequest(@Size(max = 80) String stackName, @NotEmpty @Size(min = 1, max = 5) List<@Valid CreateMonitorRequest> endpoints)`
  - `MonitorDtos.BatchCreateMonitorsResponse(List<MonitorDetailDto> created)`
  - `POST /api/v1/monitors/batch` -> `201 Created` (`MonitorController`)
- Consumes: Existing `MonitorService.create(UUID, CreateMonitorRequest)` (`MonitorService.java` stays `243` LOC untouched!).

- [ ] **Step 1:** Write failing tests in `MonitorBatchServiceTest` asserting: (a) creating a 2-endpoint Vercel+Render stack persists both and returns `2` `MonitorDetailDto`s, (b) `existingCount + batchSize > quota` throws `QUOTA_EXCEEDED` with `0` inserts, (c) if endpoint #2 fails `SsrfGuard` (`127.0.0.1`), `@Transactional` rolls back endpoint #1 cleanly, (d) batch size `> 5` returns `400 VALIDATION_FAILED`.
- [ ] **Step 2:** Run `.\mvnw.cmd -B test -Dtest=MonitorBatchServiceTest` -> verify RED.
- [ ] **Step 3:** Implement `MonitorBatchService` (`<= 90` LOC) + `MonitorDtos` records + `MonitorController.createBatch`.
- [ ] **Step 4:** Run `.\mvnw.cmd -B test -Dtest=MonitorBatchServiceTest,MonitorServiceTest` -> verify GREEN.

---

#### Task A3 — Paired Frontend + Backend Keep-Alive Modal UI (`Feature 1, Solution A`)
**Owned Files:**
- Create: `frontend/src/features/monitors/MonitorStackFields.tsx`
- Modify: `frontend/src/features/monitors/MonitorFormModal.tsx`, `frontend/src/features/monitors/useMonitors.ts`, `frontend/src/shared/api/types.ts`

**Interfaces:**
- Consumes: `POST /api/v1/monitors/batch` (`BatchCreateMonitorsRequest` / `BatchCreateMonitorsResponse`).
- Constraint: Extract dynamic stack & header row subcomponents into `MonitorStackFields.tsx` so `MonitorFormModal.tsx` drops from `250` LOC to `< 190` LOC.

- [ ] **Step 1:** Add `BatchCreateMonitorsRequest` & `useCreateMonitorBatch()` in `types.ts` / `useMonitors.ts` (invalidating `queryKeys.monitors.all` + `queryKeys.scheduler.status`).
- [ ] **Step 2:** Build `MonitorStackFields.tsx` (`<= 160` LOC) with **"Single Endpoint" vs "Full-Stack Pair (Frontend + Backend)"** switcher, Stack Name prefix (`Chef Craft`), platform tags (`Vercel | Render | Railway | Custom`), up to `5` endpoint rows, and smart default (`driftDetectionEnabled = false` for Frontend HTML row with inline explanation, `true` for Backend `/health` JSON row).
- [ ] **Step 3:** Wire into `MonitorFormModal.tsx` (single mode keeps calling `POST /api/v1/monitors`; stack mode calls `POST /api/v1/monitors/batch`).
- [ ] **Step 4:** Run `npm run typecheck && npm run build` + verify LOC `<= 250` -> GREEN.

---

#### Task A4 — Per-User Chaos Isolation, Live Telemetry & `SsrfGuard` UUID Allowlist (`Feature 6`)
**Owned Files:**
- Modify: `backend/src/main/java/com/pulseguard/common/SsrfGuard.java`, `backend/src/main/java/com/pulseguard/chaos/ChaosStateService.java`, `backend/src/main/java/com/pulseguard/chaos/ChaosController.java`, `backend/src/main/java/com/pulseguard/auth/NimbusSecurityConfig.java` (coordinated with Task A6)
- Modify Tests: `backend/src/test/java/com/pulseguard/common/SsrfGuardTest.java`, `backend/src/test/java/com/pulseguard/chaos/ChaosControllerTest.java`

**Interfaces:**
- Produces:
  - `GET /api/v1/chaos/state` (JWT-authenticated) -> `ChaosStateResponse(ChaosMode mode, String targetEndpointUrl, Instant updatedAt, long totalHits, Instant lastHitAt, Integer lastStatusCode, Integer lastLatencyMs, String expectedJsonPreview, String activeResponsePreview)` where `targetEndpointUrl` ends with `/api/v1/chaos/target/{userId}`.
  - `PUT /api/v1/chaos/state` (JWT-authenticated) -> updates only caller's `userId` state.
  - `GET /api/v1/chaos/target/{userId}` (`permitAll`) -> serves that user's active Chaos mode & increments telemetry counters (`GET /api/v1/chaos/target` retained for backward compatibility).

- [ ] **Step 1:** Write failing tests in `SsrfGuardTest` (allow `http://localhost:8080/api/v1/chaos/target/<valid-uuid>`; reject `/api/v1/chaos/target/not-a-uuid`, `/api/v1/chaos/target/../../actuator`, and any query `?x=1`) and `ChaosControllerTest` (User A sets `HTTP_500`, User B stays `HEALTHY_JSON`; hits & `lastStatusCode` increment).
- [ ] **Step 2:** Run `.\mvnw.cmd -B test -Dtest=SsrfGuardTest,ChaosControllerTest` -> verify RED.
- [ ] **Step 3:** Update `SsrfGuard` strict UUID regex, `NimbusSecurityConfig` permit `"/api/v1/chaos/target/*"`, and bounded LRU `Map<UUID, UserChaosState>` (`MAX_USERS = 1024`) in `ChaosStateService` + `ChaosController`.
- [ ] **Step 4:** Run `.\mvnw.cmd -B test -Dtest=SsrfGuardTest,ChaosControllerTest` -> verify GREEN.

---

#### Task A5 — Interactive 3-Step Chaos Studio UI (`Feature 6`)
**Owned Files:**
- Create: `frontend/src/features/chaos/ChaosWalkthroughStepper.tsx`, `frontend/src/features/chaos/ChaosPayloadPreview.tsx`
- Modify: `frontend/src/features/chaos/ChaosSimulatorPage.tsx`, `frontend/src/features/chaos/useChaos.ts`, `frontend/src/shared/api/types.ts`

**Interfaces:**
- Consumes: Updated `ChaosStateResponse` (per-user URL, `totalHits`, `lastHitAt`, `lastStatusCode`, `lastLatencyMs`, preview payloads), `useCreateMonitor`, `useCheckNow`, and `useMonitorsList` / `useIncidents`.

- [ ] **Step 1:** Build `ChaosWalkthroughStepper.tsx` (`<= 140` LOC): **Step 1** 1-click `"Create Chaos Monitor"` (using user's personal `targetEndpointUrl`) -> **Step 2** `"Lock Baseline (0/5..5/5)"` with inline `"Run Check Now"` button -> **Step 3** `"Inject Fault & Open Incident"`.
- [ ] **Step 2:** Build `ChaosPayloadPreview.tsx` (`<= 130` LOC): compact live pipeline status (`Chaos Target -> Check -> Drift Engine -> Incident`), hit counter/latency metrics, side-by-side Healthy vs Active payload preview, and immediate warning banner on active faults linking to the open incident + deterministic summary.
- [ ] **Step 3:** Integrate into `ChaosSimulatorPage.tsx` (keep `< 190` LOC) with `5s` active-tab refetch when on `/chaos`.
- [ ] **Step 4:** Run `npm run typecheck && npm run build` -> verify GREEN.

---

#### Task A6 — `[P0]` Auth Brute-Force Rate Limiter, `BCrypt(12)` & Spring Security 7.2 Headers (`[P0].2, 3, 5`)
**Owned Files:**
- Create: `backend/src/main/java/com/pulseguard/auth/AuthRateLimitFilter.java`, `backend/src/test/java/com/pulseguard/auth/AuthSecurityHardeningTest.java`
- Modify: `backend/src/main/java/com/pulseguard/auth/NimbusSecurityConfig.java`, `backend/src/main/java/com/pulseguard/common/GlobalExceptionHandler.java`

**Interfaces:**
- Produces:
  - `AuthRateLimitFilter` (`@Order(Ordered.HIGHEST_PRECEDENCE + 20)`) guarding `POST /api/v1/auth/{login,register,refresh,forgot-password}` via Redis `pulseguard:arl:ip:{ip}` (`20/min`, configurable, fail-open if Redis offline) returning RFC 7807 `429 RATE_LIMITED` + `Retry-After: 60`.
  - `GlobalExceptionHandler.handlePulseGuard`: appends `Retry-After: 60` header whenever `ErrorCode.RATE_LIMITED`.
  - `NimbusSecurityConfig`: `BCryptPasswordEncoder(12)` + `.headers(h -> h.frameOptions(f -> f.deny()).contentSecurityPolicy(c -> c.policyDirectives("default-src 'self'; frame-ancestors 'none'; base-uri 'self'")).referrerPolicy(r -> r.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)).permissionsPolicyHeader(p -> p.policy("camera=(), microphone=(), geolocation=()")))`.

- [ ] **Step 1:** Write failing tests in `AuthSecurityHardeningTest` asserting: (a) 21st login burst returns `429` with `Retry-After: 60`, (b) security headers (`Content-Security-Policy`, `Referrer-Policy`, `Permissions-Policy`, `X-Frame-Options: DENY`) appear on responses, (c) `BCryptPasswordEncoder(12)` encodes `$2a$12$` and still matches legacy `$2a$10$` hashes.
- [ ] **Step 2:** Run `.\mvnw.cmd -B test -Dtest=AuthSecurityHardeningTest` -> verify RED.
- [ ] **Step 3:** Implement `AuthRateLimitFilter` (`<= 95` LOC) + update `NimbusSecurityConfig` and `GlobalExceptionHandler`.
- [ ] **Step 4:** Run `.\mvnw.cmd -B test -Dtest=AuthSecurityHardeningTest,AuthRefreshRotationTest` -> verify GREEN.

---

#### Task A7 & A8 — Frontend `[P0]` Routes, Pitch Landing, Legal, Error Boundaries, Theme, Export & Consent-Gated GA4 (`Problem 3`, `[P0].6,7,8`, `[P1].3,4,5`)
**Owned Files:**
- Create:
  - `frontend/src/features/public/LandingPitchPage.tsx`, `frontend/src/features/public/LegalPages.tsx` (`/privacy`, `/terms`, `/security`)
  - `frontend/src/features/auth/GuestRoute.tsx`
  - `frontend/src/shared/ui/AppErrorBoundary.tsx`, `frontend/src/shared/ui/NotFoundPage.tsx`, `frontend/src/shared/ui/OfflineBanner.tsx`, `frontend/src/shared/ui/ThemeToggle.tsx`, `frontend/src/shared/ui/CookieConsentBanner.tsx`, `frontend/src/shared/ui/GlobalFooter.tsx`, `frontend/src/shared/ui/SkeletonCard.tsx`
  - `frontend/src/shared/utils/exportData.ts` (`JSON` / `CSV` export with CSV formula-injection prefix guard `=`, `+`, `-`, `@`)
  - `frontend/src/shared/analytics/ga4.ts` (`VITE_GA_MEASUREMENT_ID` gated by cookie opt-in + SPA route listener)
  - `frontend/public/favicon.svg`, `frontend/public/robots.txt`, `frontend/public/manifest.json`, `frontend/public/.well-known/security.txt`
- Modify: `frontend/index.html`, `frontend/src/router.tsx`, `frontend/src/shared/ui/AppShell.tsx`, `frontend/src/features/monitors/MonitorsPage.tsx`, `frontend/src/features/incidents/IncidentsPage.tsx`

- [ ] **Step 1:** Add SEO/OpenGraph/Twitter tags, favicon link, and tiny zero-FOUC theme bootstrap script in `frontend/index.html`; create static files in `frontend/public/`.
- [ ] **Step 2:** Create `AppErrorBoundary`, `NotFoundPage`, `OfflineBanner`, `ThemeToggle` (`dark | light | system`), `CookieConsentBanner`, `GlobalFooter`, `SkeletonCard`, `GuestRoute`, and `exportData.ts` (each `< 130` LOC).
- [ ] **Step 3:** Create `LandingPitchPage.tsx` (clear value prop + Chaos/Drift overview + `"Sign in"` / `"Get started"` CTA), `LegalPages.tsx` (`/privacy`, `/terms`, `/security`), and `ga4.ts` (never loads `googletagmanager.com` unless `VITE_GA_MEASUREMENT_ID` is non-empty AND user opted in).
- [ ] **Step 4:** Wire `React.lazy` routes, `GuestRoute`, `errorElement: <AppErrorBoundary />`, real `* -> <NotFoundPage />` in `router.tsx`; refactor `AppShell.tsx` (`< 190` LOC) to host `OfflineBanner`, `ThemeToggle`, `GlobalFooter`, and skip-to-main accessibility link; add `Export CSV/JSON` buttons on `MonitorsPage` & `IncidentsPage`.
- [ ] **Step 5:** Run `npm run typecheck && npm run build` + verify every modified file `<= 250` LOC -> GREEN.

---

### Wave B: Secure AI Assistant + Hybrid BYOK, `HttpOnly` Refresh Cookie, Neon Split & Conditional OAuth2

#### Task B1 & B2 — Flyway `V4`, Encrypted BYOK Gemini Key, Dual-Mode AI Assistant & Settings Repositioning (`Feature 7`)
**Owned Files:**
- Create:
  - `backend/src/main/resources/db/migration/V4__user_byok_and_sessions_meta.sql`
  - `backend/src/main/java/com/pulseguard/ai/UserApiKeyService.java`, `backend/src/main/java/com/pulseguard/ai/AiAssistantService.java`, `backend/src/main/java/com/pulseguard/ai/AiAssistantController.java`
  - `backend/src/test/java/com/pulseguard/ai/AiAssistantIsolationTest.java`
  - `frontend/src/features/assistant/AiAssistantPage.tsx`, `frontend/src/features/settings/SettingsPage.tsx`, `frontend/src/features/settings/ByokKeyCard.tsx`
- Modify: `backend/src/main/java/com/pulseguard/auth/UserEntity.java`, `backend/src/main/java/com/pulseguard/ai/AiUsageLogEntity.java`, `backend/src/main/java/com/pulseguard/ai/GeminiClientAdapter.java`, `frontend/src/router.tsx`, `frontend/src/shared/ui/AppShell.tsx`, `frontend/src/features/ai-usage/AiObservabilityPage.tsx`

**Schema (`V4__user_byok_and_sessions_meta.sql`):**
- `ALTER TABLE users ADD COLUMN encrypted_gemini_api_key BYTEA NULL, ADD COLUMN gemini_key_mask VARCHAR(20) NULL;`
- `ALTER TABLE refresh_sessions ADD COLUMN user_agent VARCHAR(255) NULL, ADD COLUMN ip_summary VARCHAR(64) NULL, ADD COLUMN last_used_at TIMESTAMPTZ NULL;`
- Replace `chk_ai_usage_operation_type` on `ai_usage_logs` to allow `('DRIFT_EXPLAIN', 'INCIDENT_EMBED', 'SIMILARITY_QUERY', 'ASSISTANT_CHAT')`.

**Interfaces:**
- `PUT /api/v1/settings/ai-key` (`{ "apiKey": "AIza..." }`) -> encrypts via `AesGcmCryptoService.encryptJsonMap(Map.of("k", key))`, returns `{ "configured": true, "maskedKey": "AIza••••1234" }`; `DELETE /api/v1/settings/ai-key` -> `204`.
- `POST /api/v1/ai/assistant` (`{ "mode": "INCIDENT_QA" | "HELP_GUIDE", "incidentId": UUID?, "question": String(3..1000) }`) -> verifies `incidentService.getOwnedIncident(userId, incidentId)`, checks daily free server-key quota (`pulseguard:ai:daily:{userId}:{yyyy-MM-dd}`, default `10/day`) when no BYOK key is set, calls `GeminiClientAdapter.generateAssistantReply(systemPrompt, userContextJson, optionalUserApiKey)` using `GenerateContentConfig.builder().systemInstruction(...).maxOutputTokens(1024)`.
- UI: Sidebar replaces `AI usage` with **`AI assistant`** (`/assistant`) + **`Settings`** (`/settings`), embedding `AiObservabilityPage` as a tab under `/settings` with explicit disclaimer *"Estimated PulseGuard AI Activity (not live Google Cloud Billing)"*.

- [ ] **Step 1:** Write failing tests in `AiAssistantIsolationTest` asserting: (a) User A querying User B's `incidentId` returns `404 NOT_FOUND`, (b) prompt builder never includes raw response bodies, `.env` keys, or monitor encrypted headers, (c) free server-key allowance blocks 11th daily request with `QUOTA_EXCEEDED`, while a BYOK user bypasses server daily quota, (d) masked key response never exposes plaintext key.
- [ ] **Step 2:** Run `.\mvnw.cmd -B test -Dtest=AiAssistantIsolationTest` -> verify RED.
- [ ] **Step 3:** Write `V4` migration, `UserApiKeyService`, `AiAssistantService`, `AiAssistantController`, `GeminiClientAdapter` BYOK overload (with `try (Client c = Client.builder().apiKey(userKey).build())`), and frontend `/assistant` + `/settings` pages.
- [ ] **Step 4:** Run `.\mvnw.cmd -B test` + `npm run typecheck && npm run build` -> verify GREEN.

---

#### Task B3 — `HttpOnly` Refresh Cookie, `Origin` CSRF Guard, Active Sessions UI & `vercel.json` (`[P0].1` + `[P1].2`, Locked `Q4`)
**Owned Files:**
- Create: `backend/src/main/java/com/pulseguard/auth/RefreshCookieHelper.java`, `backend/src/main/java/com/pulseguard/auth/SessionController.java`, `backend/src/test/java/com/pulseguard/auth/RefreshCookieAndSessionTest.java`, `frontend/vercel.json`, `frontend/src/features/settings/ActiveSessionsCard.tsx`
- Modify: `backend/src/main/java/com/pulseguard/auth/AuthController.java`, `backend/src/main/java/com/pulseguard/auth/AuthService.java`, `backend/src/main/java/com/pulseguard/auth/RefreshSessionEntity.java`, `backend/src/main/java/com/pulseguard/auth/NimbusSecurityConfig.java`, `frontend/src/shared/store/authStore.ts`, `frontend/src/shared/api/apiClient.ts`, `frontend/src/features/auth/ProtectedRoute.tsx`

**Interfaces:**
- `RefreshCookieHelper`: builds `ResponseCookie.from("pg_refresh", token).httpOnly(true).secure(cookieSecure).sameSite("Lax").path("/api/v1/auth").maxAge(Duration.ofDays(refreshTtlDays)).build()`; validates `Origin` header matches `pulseguard.cors.allowed-origin` on cookie-bearing `POST /api/v1/auth/{refresh,logout}` (`403 ACCESS_DENIED` on mismatch).
- `CorsConfiguration`: sets `config.setAllowCredentials(true)` strictly for the explicit single `allowedOrigin` (never `*`).
- `SessionController`: `GET /api/v1/auth/sessions`, `DELETE /api/v1/auth/sessions/{id}`, `POST /api/v1/auth/sessions/revoke-all` (plus `POST /api/v1/auth/account/delete` requiring current password re-auth).
- `authStore.ts`: `accessToken` kept strictly in RAM (removed from `persist.partialize`; `localStorage` stores zero tokens). `ProtectedRoute` triggers silent `POST /api/v1/auth/refresh` (`credentials: "include"`) on fresh page load if `accessToken === null`.
- `frontend/vercel.json`:
  ```json
  {
    "$schema": "https://openapi.vercel.sh/vercel.json",
    "rewrites": [
      { "source": "/api/:path*", "destination": "https://<BACKEND_HOST>/api/:path*" },
      { "source": "/(.*)", "destination": "/index.html" }
    ]
  }
  ```

- [ ] **Step 1:** Write failing tests in `RefreshCookieAndSessionTest` asserting: (a) `/login` sets `Set-Cookie: pg_refresh=...; HttpOnly; SameSite=Lax; Path=/api/v1/auth`, (b) `/refresh` rotates cookie and rejects mismatched `Origin: https://evil.example` with `403`, (c) `/sessions` lists active devices and `revoke-all` revokes all active rows.
- [ ] **Step 2:** Run `.\mvnw.cmd -B test -Dtest=RefreshCookieAndSessionTest` -> verify RED.
- [ ] **Step 3:** Implement `RefreshCookieHelper`, `SessionController`, `AuthController`/`AuthService` updates, `ActiveSessionsCard.tsx`, `authStore.ts`/`apiClient.ts` updates, and `frontend/vercel.json`.
- [ ] **Step 4:** Run `.\mvnw.cmd -B test` + `npm run typecheck && npm run build` -> verify GREEN.

---

#### Task B4 — Neon `-pooler` / Direct Flyway Split & `/actuator/health/readiness` (`Problem 4` + `[P0].9`)
**Owned Files:**
- Modify: `backend/src/main/resources/application.yaml`, `.env.example`
- Create: `docs/roadmap/neon-ops-and-recovery.md` (Neon backup/branch restore drill + `-pooler` vs direct configuration guide)

**Config Changes (`application.yaml`):**
- Add `spring.flyway.url: ${NEON_DIRECT_JDBC_URL:${spring.datasource.url}}`, `spring.flyway.user: ${NEON_USERNAME:pulseguard}`, `spring.flyway.password: ${NEON_PASSWORD:pulseguard}`.
- Add `management.endpoint.health.probes.enabled: true` & `management.endpoint.health.show-details: when_authorized` (exposing `/actuator/health/liveness` and `/actuator/health/readiness` including DB + Redis indicators).

- [ ] **Step 1:** Add Flyway direct-URL separation + Actuator probes to `application.yaml` and document `NEON_DIRECT_JDBC_URL` in `.env.example`.
- [ ] **Step 2:** Write WebMvc/Boot context assertion test confirming `/actuator/health/readiness` is permitted & responds `200`/`503` cleanly.
- [ ] **Step 3:** Run `.\mvnw.cmd -B test` -> verify GREEN.

---

#### Task B5 — Flyway `V5`, Email Verify/Reset, SHA-256 Recovery Code & Conditional OAuth2 (`Feature 8` + `[P0].4`, Locked `Q3`)

> [!IMPORTANT]
> **MANDATORY REMINDER CHECKPOINT FOR SUMEET (`Q3` Lock):**
> When Sumeet manually sets up **Google / GitHub OAuth2 Client IDs & Secrets** in production, the implementing AI agent MUST stop and remind Sumeet:
> - Google OAuth2 auto-verifies via `email_verified=true` and GitHub via `/user/emails` (`primary && verified`), so social-login users never need a separate Resend verification email.
> - **However**, users registering via email + password (`/register`) remain unverified while `PULSEGUARD_REQUIRE_VERIFIED_EMAIL=false` (Resend sandbox mode). Ask Sumeet whether he has now verified a Resend custom domain to flip `PULSEGUARD_REQUIRE_VERIFIED_EMAIL=true` for email/password accounts!

**Owned Files:**
- Create:
  - `backend/src/main/resources/db/migration/V5__auth_lifecycle_and_oauth2.sql`
  - `backend/src/main/java/com/pulseguard/auth/AuthActionTokenEntity.java`, `AuthActionTokenRepository.java`, `PasswordResetAndVerifyService.java`, `RecoveryCodeService.java`, `OAuth2SuccessHandler.java`, `OAuth2SecurityConfig.java`
  - `backend/src/test/java/com/pulseguard/auth/PasswordResetAndOAuth2Test.java`
  - `frontend/src/features/auth/VerifyEmailPage.tsx`, `ForgotPasswordPage.tsx`, `ResetPasswordPage.tsx`, `OAuthCallbackPage.tsx`
- Modify: `backend/pom.xml` (add **`spring-boot-starter-security-oauth2-client`** — non-deprecated Boot `4.2.0` starter!), `backend/src/main/java/com/pulseguard/auth/UserEntity.java`, `AuthController.java`, `frontend/src/router.tsx`, `frontend/src/features/auth/LoginPage.tsx`, `frontend/src/features/settings/SettingsPage.tsx`

**Schema (`V5__auth_lifecycle_and_oauth2.sql`):**
- `ALTER TABLE users ALTER COLUMN password_hash DROP NOT NULL;`
- `ALTER TABLE users ADD COLUMN email_verified_at TIMESTAMPTZ NULL, ADD COLUMN oauth_provider VARCHAR(20) NULL, ADD COLUMN oauth_subject VARCHAR(128) NULL, ADD COLUMN recovery_code_hash CHAR(64) NULL;`
- `CREATE UNIQUE INDEX uq_users_oauth_identity ON users(oauth_provider, oauth_subject) WHERE oauth_provider IS NOT NULL;`
- `CREATE TABLE auth_action_tokens (id UUID PK, user_id UUID FK ON DELETE CASCADE, purpose VARCHAR(24) CHECK (purpose IN ('VERIFY_EMAIL','RESET_PASSWORD')), token_hash CHAR(64) UNIQUE NOT NULL, expires_at TIMESTAMPTZ NOT NULL, used_at TIMESTAMPTZ NULL, created_at TIMESTAMPTZ NOT NULL);`

**Security Invariants:**
- `PasswordResetAndVerifyService`: single-use SHA-256 hashed tokens, `MessageDigest.isEqual` comparison, generic `200 OK` on `/forgot-password` (zero account enumeration), revokes all `refresh_sessions` on password reset.
- `OAuth2SecurityConfig`: annotated with `@ConditionalOnProperty(prefix = "pulseguard.oauth2", name = "enabled", havingValue = "true")` so local runs without OAuth keys start cleanly with zero errors.
- `OAuth2SuccessHandler`: looks up `(provider, subject)` first (`String.valueOf(githubId)`); only links by email when Google `email_verified == true` or GitHub `/user/emails` (`scope: read:user,user:email`) returns `primary && verified`; sets `HttpOnly` refresh cookie and redirects to `/auth/callback`.

- [ ] **Step 1:** Write failing tests in `PasswordResetAndOAuth2Test` covering: (a) reset token single-use + revokes all active sessions, (b) unverified OAuth email refuses auto-linking to existing password account (account-takeover defense), (c) Google `email_verified=true` marks `email_verified_at` automatically, (d) SHA-256 recovery code generates once and verifies constant-time.
- [ ] **Step 2:** Run `.\mvnw.cmd -B test -Dtest=PasswordResetAndOAuth2Test` -> verify RED.
- [ ] **Step 3:** Add `spring-boot-starter-security-oauth2-client` to `pom.xml`, implement `V5` migration, backend services/handlers, and frontend auth lifecycle pages + recovery code card in `/settings`.
- [ ] **Step 4:** Run `.\mvnw.cmd -B test` + `npm run typecheck && npm run build` -> verify GREEN.

---

### Wave C: Grouped Dashboards & Collaborative Team Workspaces (`Feature 1B` + `Feature 4`)
*(Defer until after Phase-A pitch validation; requires careful multi-tenant refactor across monitors, incidents, alert channels, scheduler, and `pgvector` RAG.)*

- **Task C1 (`Feature 1B` — Monitor Groups):** Add `monitor_groups` (`id`, `workspace_id`, `name`, `stack_type`, `created_at`) + nullable `group_id` & `role_label` on `monitors` in `V6__monitor_groups_and_workspaces.sql`; render collapsible Project Rollup Cards (`Chef Craft: 2/2 Up`) on `MonitorsPage.tsx`.
- **Task C2 (`Feature 4` — Workspaces & Git-Style Activity Backend):** Add `workspaces`, `workspace_members` (`OWNER | EDITOR | VIEWER`), `workspace_invites` (SHA-256 token hash), and `workspace_activity_logs` (`actor_user_id`, `action_type`, `summary`, `occurred_at`) in `V6`; backfill 1 personal workspace per existing user; enforce role checks via `WorkspaceAccessService` across `monitors`, `incidents`, `alert_channels`, `scheduler_settings`, and `incident_memories` (`pgvector` filtered strictly by `workspace_id`!).
- **Task C3 (`Feature 4` — Team Switcher, Invites & Activity Feed UI):** Add Workspace Switcher in `AppShell`, `/invite/:token` acceptance flow, Member RBAC management in `/settings`, and Git-style Activity Feed timeline.

---

### Wave D: External-Blocked Hosting Ops, Phase-C Caps & Opt-In AI-Opinion Backlog (`Q5` Locked)

- **Task D1 (Hosting Ops — Blocked until Sumeet picks VM):** `compose.prod.yaml` + Caddy automatic HTTPS reverse proxy + `-Xmx512m` JVM tuning for OCI Always Free (`2 OCPU / 12 GB ARM`) or GCP `e2-micro` (`1 GB` + swap).
- **Task D2 (Phase C Public Market Launch):** Env-configurable `pulseguard.quotas.default-monitors` (drop from `25` to `5` for new public signups) + optional Sentry / Grafana Faro crash reporting (`[P0].9`).
- **Task D3 (Opt-In AI-Opinion Backlog — Do NOT build unless explicitly requested):**
  1. Public Status Pages & Embeddable SVG Uptime Badges (`/status/:slug`)
  2. Automated Post-Resolution AI Incident Post-Mortems
  3. Historical Uptime & SLA Analytics (`7d / 30d / 90d` over `check_rollups`)
  4. Multi-Stage SSL/TLS Expiry Alerts (`30d / 14d / 7d`) & Issuer Details
  5. Multi-Region Synthetic Probes & Chained User-Journey Checks
  6. CI/CD Canary / Post-Deploy Verification Webhook Gate
  7. Server-Sent Events (`SseEmitter` on Java 21 Virtual Threads) for instant dashboard push updates + `Cmd+K` Command Palette (`[P2].1`)

---

## 7. Verification Gates (Required After Every Task When Coding Begins)

```powershell
# 1. Backend full JUnit 5 + WebMvc + JPA suite (must exit 0, 0 failures/errors/skipped)
$env:MAVEN_USER_HOME = 'D:\software\Installed\.m2'
Set-Location 'D:\codes\PulseGuard\backend'
.\mvnw.cmd -B test

# 2. Frontend strict TypeScript + Vite production build (must exit 0)
Set-Location 'D:\codes\PulseGuard\frontend'
npm run typecheck
npm run build

# 3. Constitution Principle I LOC Ceiling Gate (must return 0 violations)
Get-ChildItem -Recurse 'D:\codes\PulseGuard\backend\src\main','D:\codes\PulseGuard\frontend\src' -Include *.java,*.ts,*.tsx |
  ForEach-Object { $lines = (Get-Content $_.FullName).Count; if ($lines -gt 250) { Write-Error "LOC ceiling exceeded ($lines): $($_.FullName)" } }
```

### Per-Wave E2E Acceptance Checklist
- **Wave A:** Open `/` (Pitch Landing + Cookie Banner blocks GA4 until accepted + Dark/Light toggle) -> login -> create a 2-URL Vercel+Render pair from one modal -> run 3-step `/chaos` walkthrough with per-user URL & diff preview -> verify branded Resend HTML email + `List-Unsubscribe` header -> verify 21st login burst returns `429` + `Retry-After`.
- **Wave B:** Save masked BYOK key in `/settings` -> query `/assistant` (`INCIDENT_QA` + `HELP_GUIDE`) & verify cross-user isolation -> reload browser and confirm `localStorage` holds zero tokens while `pg_refresh` `HttpOnly` cookie silently restores session -> verify `/actuator/health/readiness` -> run mock OAuth2 & password-reset tests.
- **Wave C:** Invite a second user to a shared workspace -> modify monitor & promote baseline as User 2 -> confirm both users see Git-style Activity Log entries & shared alert delivery.
