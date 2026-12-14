# PulseGuard Future Plans & Feature Roadmap

> **Purpose:** Captures upcoming UX and architecture upgrades requested by **Sumeet** so future engineering sessions (human or AI coding agent) can immediately understand *why* the feature is needed, *what* constraints exist in the current codebase, and *how* to implement it cleanly without breaking existing guarantees.

---

## Feature 1: Multi-Endpoint / Paired Frontend + Backend Monitor Creation (Keep-Alive Stack Mode)

### 1. What Sumeet Requested (Problem Statement & User Need)
- When hosting full-stack projects on free tiers (e.g., **Frontend on Vercel** + **Backend on Render or Railway**), Render/Railway free services spin down after ~15 minutes of inactivity.
- Right now in PulseGuard, a user must click **`+ New monitor`** separately for each service:
  1. Monitor 1 for the Frontend URL (e.g., `https://chef-craft.vercel.app/`), and
  2. Monitor 2 for the Backend `/health` URL (e.g., `https://chefcraft-app.onrender.com/health`).
- **Real User Trap Observed During Live Testing (`chef-craft.vercel.app`):**
  - If a user only adds their main frontend URL (`https://chef-craft.vercel.app/`), PulseGuard only pings Vercel's CDN.
  - The user's Render backend (`https://chefcraft-app.onrender.com`) still goes to sleep after 15 minutes, making the site feel slow/broken (3.2s+ / cold-start cascades + `401` redirects on initial load).
- **Sumeet's Goal:**
  - Eliminate manual friction and confusion. From a **single `+ New monitor` box / form**, a user should be able to add **both Frontend + Backend URLs (or multiple service links like Vercel + Render + Railway)** in one flow — optionally selecting presets/labels — so automation works out-of-the-box without needing to figure out separate monitors every time.

---

### 2. Why Naive "One Row = Multiple URLs" Breaks Current Architecture
In the current codebase (`D:\codes\PulseGuard`), each `MonitorEntity` owns a strict 1:1 runtime lifecycle:
1. **Independent State Machine (`MonitorStateMachine.java`):** Tracks `PENDING -> UP -> DEGRADED -> CONFIRMED_DOWN -> RECOVERED` and `consecutiveFailures` per URL. Mixing an HTML frontend and a JSON backend in one monitor row corrupts status if Vercel returns `200 OK` while Render returns `500` or times out.
2. **Zero-PII Schema Drift Engine (`DriftConsumer.java` + `SchemaInferer.java`):** Learns a single `N = 5` `SchemaBaseline` AST per `monitor_id`. A frontend returns `text/html`, whereas a backend `/health` route returns `application/json`. Sharing one baseline across both is invalid.
3. **Alert Deduplication & Clarity (`AlertConsumer.java`):** Redis cooldown key `pulseguard:cooldown:{monitorId}:{kind}` and incident messages identify the exact broken endpoint.

**Core Design Rule:** Multiple URLs entered in one UI form MUST still execute as independent underlying `MonitorEntity` probes cleanly linked at the creation UX or Project Group level.

---

### 3. Recommended Solutions (Two-Stage Implementation Plan)

#### Solution A — Quick Multi-Endpoint / Stack Form in Existing Modal (Recommended First, Zero DB Migration)
Upgrade `MonitorFormModal.tsx` (and optionally add a batch endpoint) so one form submission creates 1..N monitors cleanly:

- **UI Changes (`frontend/src/features/monitors/MonitorFormModal.tsx`):**
  - Keep existing **Single Endpoint** tab/mode as default for simple checks.
  - Add a **Full-Stack / Multi-URL** mode (or a `+ Add another endpoint` list pattern matching the existing `Custom headers` dynamic row UX):
    - Optional **Project / Stack Name** (e.g., `Chef Craft`), used as prefix (`Chef Craft — Frontend (Vercel)`, `Chef Craft — Backend (Render)`).
    - Dynamic list of endpoints (`label`, `platformTag`: `Vercel | Render | Railway | Custom`, `targetUrl`, `httpMethod`, `driftDetectionEnabled`).
    - Smart default hint: show an inline tip reminding users that frontend URLs return HTML (auto-suggest `driftDetectionEnabled = false`) while backend `/health` JSON APIs keep `driftDetectionEnabled = true`.
    - Shared schedule controls (`KEEP_ALIVE_10M` `600s` or `STANDARD`, `degradedLatencyMs`, `timeoutMs`) apply across all rows in the batch.
- **Backend Option (Clean Batch Creation):**
  - Either reuse `POST /api/v1/monitors` sequentially/in parallel for small counts (`2..5` URLs), OR add `POST /api/v1/monitors/batch` in `MonitorController.java` + `MonitorService.java` respecting the existing per-user rate limit (`UserRateLimiter.java`) and validating every URL through `SsrfGuard.java` + `AesGcmCryptoService.java` atomically inside one `@Transactional` call.

#### Solution B — Composite Project Groups (Full v2 Grouped Dashboard, Flyway `V4`)
If grouped dashboards (`Chef Craft: 2/2 Healthy`) are desired alongside batch creation:

- **Database Migration (`backend/src/main/resources/db/migration/V4__monitor_groups.sql`):**
  - Add table `monitor_groups` (`id UUID PK`, `user_id UUID FK -> users(id)`, `name VARCHAR(120)`, `stack_type VARCHAR(32)`, `created_at TIMESTAMPTZ`).
  - Add nullable column `group_id UUID REFERENCES monitor_groups(id) ON DELETE SET NULL` + `role_label VARCHAR(40)` (e.g., `frontend`, `backend`, `worker`) on `monitors`.
- **Dashboard UX (`frontend/src/features/monitors/MonitorsPage.tsx`):**
  - Render grouped collapsible project cards showing rollups (`2/2 Up` or `1 Degraded — Backend Render`) while clicking any child opens its exact `/monitors/:id` latency/TLS/schema-baseline screen unchanged.
- **Why Wait for v2:** Keeps v1 migrations (`V1`–`V3`), `MonitorStateMachine`, and `DriftConsumer` untouched until real multi-project usage justifies a `V4` migration.

---

### 4. Ready-to-Use Implementation Prompt (For Future Coding Session)

> Copy-paste this prompt into a fresh coding session when ready to build **Solution A**:
>
> "Read `D:\codes\PulseGuard\future_plans.md` (Feature 1, Solution A) alongside `MonitorFormModal.tsx`, `MonitorController.java`, `MonitorService.java`, `MonitorDtos.java`, and `SsrfGuard.java`. Implement multi-endpoint Keep-Alive / Stack creation in `+ New monitor` so a user can submit 1 or multiple paired URLs (e.g. Frontend on Vercel + Backend `/health` on Render/Railway) from a single modal, keeping per-URL `MonitorEntity` probes independent, validating all URLs via `SsrfGuard`, preserving all existing tests, and adding unit/frontend verification tests."

---

## Problem 2 (CRITICAL BLOCKER FOR PUBLIC LAUNCH): 24/7 Always-On Free Hosting for PulseGuard Backend

> [!CAUTION]
> **MANDATORY INSTRUCTION FOR ANY AI AGENT READING THIS FILE:**
> Before writing deployment or production-launch code for PulseGuard, **STOP and ALERT Sumeet first** about this hosting & email/quota blocker, and ask the **Checklist Questions** below before proceeding!

### 1. What Sumeet Asked / The Core Dilemma
- Right now PulseGuard's Frontend can sit on **Vercel Free** (static React SPA), while the **Spring Boot Backend** runs locally on Sumeet's laptop (`localhost:8080`).
- **The Problem:** If Sumeet deploys PulseGuard itself on a free sleeping host (like **Render Free** or **Koyeb Free**) to run it 24/7 for beginners:
  - Render Free spins down after **15 minutes** of inactivity; Koyeb Free scales to zero after **1 hour**.
  - Once PulseGuard's Spring Boot container sleeps, **`LeaseWorker` (`@Scheduled`) and Aiven Kafka consumers stop completely** — meaning PulseGuard stops pinging other people's websites!
  - Putting self-ping logic inside the same sleeping backend does **not** reliably solve this (once suspended, internal timers stop, and deploy restarts drop state).
- **Sumeet's Question:** Which **cheapest or 100% free always-on 24/7 server** can host PulseGuard's Java backend + Docker image permanently without sleeping so it keeps beginners' sites alive 24/7?

---

### 2. Verified Free-Tier Always-On Server Options (2026 Reality Check)

True 24/7 card-less PaaS free tiers for long-running JVM containers practically do not exist anymore. Here are the real trade-offs verified against current 2026 provider limits:

| Provider | Free Allowance & Specs | Always-On 24/7? | Mandatory Catch / Limitation | PulseGuard JVM Fit |
| :--- | :--- | :--- | :--- | :--- |
| **Oracle Cloud (OCI) Always Free** *(Best pure specs)* | **ARM Ampere A1:** `1,500 OCPU-hrs + 9,000 GB-hrs/mo` (~continuous **2 OCPUs + 12 GB RAM**, reduced from 24 GB) OR 2x AMD Micro (`1 GB RAM`), `200 GB` storage, `10 TB` egress | **Yes** (Raw Linux VM) | 1. Valid **credit/debit card required** (`$1-$10` auth hold; prepaid/virtual cards often rejected).<br>2. Frequent **"Out of Capacity"** on ARM in popular regions.<br>3. **Idle reclamation:** OCI can reclaim VMs if CPU stays `< 20%` for 7 days. | **Best fit** (`12 GB RAM` runs Spring Boot + Kafka easily with zero OOM). |
| **Google Cloud (GCP) `e2-micro`** | **1 `e2-micro` VM** (`1 GB RAM`) in eligible US regions (Oregon, Iowa, South Carolina) | **Yes** (Raw Linux VM) | 1. Credit card + active billing account required.<br>2. Pure Ubuntu/Debian SSH setup (Docker, Nginx, TLS via Certbot).<br>3. Only `1 GB RAM` (requires `-Xmx512m` + swap file). | Tight fit, works if JVM heap is capped cleanly. |
| **Fly.io Free Allowance** | **$5/month recurring credit** (`shared-cpu-1x 256MB` ~$2.19/mo) | **Only with card** | 1. **Without card:** trial stops machines after `5 minutes`.<br>2. **With card:** `$5/mo` covers `256 MB` easily, but Spring Boot 4.2 + Kafka + GenAI SDK typically needs `512 MB+` or native-image / tight `-Xmx` tuning, else bandwidth/RAM overages bill immediately. | Tight memory fit unless JVM tuned / GraalVM / `$5` cap monitored. |
| **Render Free** | `750 hrs/mo`, `512 MB RAM`, `5 GB` egress | **No** (`15m` idle sleep) | Cannot host PulseGuard's scheduler (`24/7` fails). Always-on paid tier starts at **$7/mo**. | Cannot be used on free tier for PulseGuard backend. |
| **Koyeb Free** | `512 MB RAM`, `0.1 vCPU` | **No** (`1h` scale-to-zero) | Card required + **$29 pre-auth hold**; `0.1 vCPU` heavily throttled; sleeps after `1h`. | Cannot run 24/7 Keep-Alive scheduler reliably on free tier. |
| **Cloudflare Workers** *(Hybrid Trigger Option)* | `100,000 req/day` free Edge Cron Triggers | **Yes** (Serverless edge, no VM) | Cannot run Spring Boot JVM directly — *however*, a tiny free Worker Cron can ping an external wake endpoint every 10 min **if** architecture changes from JVM scheduler to stateless trigger. | Possible architectural alternative only if avoiding VM management. |

---

### 3. Additional Public Launch Blockers to Remember
When moving from personal side-project -> public app for beginners:
1. **Resend Custom Domain (`RESEND_FROM_EMAIL`):** Sandbox `onboarding@resend.dev` only delivers alerts to the owner's email. Public users adding their own email in `/alerts` require a DNS-verified custom domain in Resend.
2. **Public Multi-Tenant Free-Tier Quotas *(Phase C / Market Launch only — NOT a blocker during early Pitch)*:** Currently max monitors per user = `25` and AI cache = `24h`. Early traffic will be small and runs fine on Sumeet's existing Gemini free tier; lower per-user caps (`3-5` monitors + daily AI cap) only when opening widely to beginners.
3. **Chaos Simulator User Isolation:** Ensure Chaos state changes are per-user (`chaos_states` keyed by `userId`) rather than global so two live beginners don't break each other's tests.

---

### 4. Alert Questions for AI Agent to Ask Sumeet Next Time
*(When Sumeet brings `future_plans.md` into a future session, ask these before proceeding):*

1. **Current Rollout Stage Check:** *"Abhi hum **Phase A (Live Deploy + Pitch + Analytics/Google Business Learning)** mein hain ya **Phase C (Full Public Beginner Launch)** par ja rahe hain?"*
2. **Card vs Card-less Hosting:** *"Do you have a valid non-prepaid debit/credit card available for **Oracle Cloud Always Free** (`2 OCPU / 12 GB RAM`) or **GCP `e2-micro`** (`1 GB RAM`), or do you want a paid cheap VPS (~$4-$7/mo like Render/Hetzner) instead?"*
3. **Resend Domain:** *"Do you own a domain to verify in Resend so any beginner (or live pitch reviewer) can receive alert emails, or should Webhooks (Discord/Slack) + owner-verified Resend be used during the pitch phase?"*
4. **Analytics & Post-Deploy Setup:** *"Live deploy ke saath Google Analytics (GA4 SPA pageviews + custom events), SEO/meta tags, aur Google Business / Search Console setup abhi integrate karna hai?"*

---

## Problem 3: Phased Rollout Strategy (Pitch -> Early Live Deploy -> Analytics & Post-Deploy Learning -> Public Market Launch)

### 1. What Sumeet Stated (Context & Reality Check)
- **No Premature Over-Engineering:** PulseGuard is a newly built project — it will NOT get 10,000 users on Day 1, and Sumeet is already running on the **Gemini free tier** intentionally (with `24h` Redis diff-explanation caching already built).
- **Goal Before Public Market Launch:**
  1. **Deploy Early for Idea Pitch + Real-World Ops Learning:** Deploy PulseGuard live soon so Sumeet can **pitch the idea**, gather early feedback, and learn **post-deployment skills** outside pure coding — specifically **Google Analytics (GA4)**, **Google Business / Google Search Console**, DNS/SSL, production monitoring, and live user behavior.
  2. **Polish & Harden:** Fix UX friction (like Feature 1 Multi-Endpoint Stack creation + Chaos isolation + custom domain alerts) based on real deployed usage.
  3. **Public Market Release Later:** Only after learning post-deploy analytics and validating the pitch, open it broadly as a product for beginners.

### 2. Technical Gaps / Solutions Needed for This Phased Strategy
- **Gap 1 — Zero Frontend Analytics (`GA4`) Right Now:**
  - `frontend/` is a client-side React Router SPA (`router.tsx`). Standard static GA scripts only fire once on hard page load unless hooked into route changes (`useLocation()`).
  - **Solution:** Add lightweight opt-in GA4 (`VITE_GA_MEASUREMENT_ID`) route-view + key funnel event tracking (`monitor_created`, `chaos_tested`, `ai_explain_clicked`) gated cleanly by env var so local/test runs send nothing.
- **Gap 2 — Search / Shareability & Live Pitch Readiness:**
  - Add clean `<title>`, OpenGraph/meta description, favicon, and a safe **read-only Demo / Pitch mode** (or quick pre-seeded Chaos walkthrough guide) so people viewing the pitch don't get stuck on an empty `/login` wall without context.
- **Gap 3 — Keeping Strict Scope Discipline:**
  - Do NOT build heavy billing, multi-tenant rate-tier UIs, or 10k-user infrastructure during Phase A. Prioritize **clean live deployment + pitch polish + GA4/Google visibility** first, and defer multi-tenant quota downgrades (`Problem 2 §3.2`) until **Phase C (Market Launch)**.

---

## Feature 4: Collaborative Team Workspaces & Git-Style Activity Feed

### 1. User Review & Collaborative Vision (Sumeet's Point of View)
- **Single-User Isolation Validation:** Sumeet confirmed that isolating monitors and incidents per user is ideal when developers work independently on separate projects (*"Uski website uska kaam, meri website mera kaam"*).
- **The Collaborative Gap:** When two friends build and host the **same website together on free tiers** (e.g., Vercel Free due to budget constraints) and both actively use, test, and modify it:
  1. **Shared Change Visibility (`git commit` / `git push` Mental Model):** Whatever edits, baseline approvals, or broken runs happen on that project should be visible to **both** teammates in one place — not hidden inside one person's private account.
  2. **Shared Incident Alerts:** Whenever a failure or silent drift occurs while either friend is working on the live site, alerts should notify **both** collaborators automatically.

### 2. Proposed Architectural Solutions
1. **Zero-Code Workaround Available Today:**
   - Use one shared project account or configure **multiple Alert Channels** in `/alerts` (Friend 1 email + Friend 2 email, or a shared Discord/Slack Webhook). `AlertConsumer.java` dispatches alerts across all enabled channels for that user.
   - *Limitation:* No per-developer identity or commit-style author history.
2. **Full Team Workspace Architecture (Future Flyway `V4/V5` Upgrade):**
   - **Data Model Additions:**
     - `workspaces` (`id UUID PK`, `name`, `owner_user_id`, `created_at`)
     - `workspace_members` (`workspace_id`, `user_id`, `role` ENUM `OWNER | EDITOR | VIEWER`, `joined_at`)
     - `workspace_activity_logs` (`id`, `workspace_id`, `actor_user_id`, `action_type` e.g. `MONITOR_CREATED | MONITOR_UPDATED | BASELINE_PROMOTED | INCIDENT_RESOLVED | CHAOS_CHANGED`, `summary`, `occurred_at`)
   - **Access & Query Layer:**
     - Refactor `monitors`, `incidents`, `alert_channels`, and `scheduler_settings` ownership checks via `SecurityActor` from `user_id` to authorized `workspace_id` membership (`WHERE EXISTS (SELECT 1 FROM workspace_members ...)`).
     - `AlertConsumer` notifies **all enabled Alert Channels** inside that shared `workspace_id`.
   - **UI Additions (`AppShell` & Dashboard):**
     - Top-bar **Workspace Switcher** (`Personal` vs `Chef Craft Team`) + simple Invite by email modal.
     - Git-style **Activity Feed** timeline showing `"Sumeet promoted baseline v2"`, `"Friend changed target interval to 600s"`, etc.

---

## Feature 5: Branded & Informative Resend HTML Email Alerts

### 1. User Review & Point of View
- After receiving live test notifications (`[PulseGuard INFO] 10-Request Live Test API - RECOVERED`) in Gmail, Sumeet reviewed the message formatting and found the current email body overly plain and generic (`4` plain text `<p>` lines in `ResendEmailClient.renderHtml()`).

### 2. Proposed Solution (`ResendEmailClient.java` + `AlertDtos.java`)
- Upgrade `AlertPayload` and `ResendEmailClient.renderHtml()` into a crisp, Gmail-safe **transactional HTML card layout** (inline CSS + clean typography) containing:
  - **Header Badge:** Severity pill (`BREAKING`, `CRITICAL`, `INFO`) + Monitor Name + Target URL.
  - **Structured Metrics Block:** Transition/Kind, HTTP status or latency, exact `Occurred at` timestamp.
  - **Drift Context (when `SCHEMA_DRIFT`):** Exact broken JSON path table (`$.data.tracking_id`, `Expected -> Observed`) + cached AI root-cause one-liner if present.
  - **Direct Action CTA Button:** Deep link straight to `<FRONTEND_URL>/incidents/{incidentId}` (preserving full XSS protection via `escapeHtml`).

---

## Problem 4: Neon PostgreSQL Cold-Start Timeout & Production Startup Resilience

### 1. Observed Issue (Localhost Incident)
- On Neon Free Tier, compute endpoints auto-suspend after ~5 minutes of inactivity (`suspend_timeout_seconds: 0`).
- After ~18 hours of idle time, a `start_compute` wake-up on `ep-dry-frog-bi2db9b2` (`aws-ap-southeast-1`) took **72.8 seconds** instead of the usual `< 1 second`, causing Neon's proxy to return `ERROR: The endpoint is taking longer than expected to become active` and crashing Spring Boot / Flyway on startup.

### 2. Current Localhost Workaround
- Added `connection-timeout: 60000` (1 minute per attempt) and `initialization-fail-timeout: 180000` (3 minutes total = at least 3 x 1-minute retries) in `backend/src/main/resources/application.yaml` under `spring.datasource.hikari`.

### 3. Production Improvement Plan
- **Improve before Production Launch:** Relying on a 3-minute Hikari startup wait is only a localhost safety net. In production:
  1. **Eliminate Long Cold Starts:** Keep the database warm via 24/7 `LeaseWorker` / `KEEP_ALIVE_10M` traffic, or disable/increase `suspend_timeout_seconds` on a paid Neon plan.
  2. **Connection Pooling & Startup Resilience:** Evaluate Neon's PgBouncer pooled host (`-pooler`) for runtime queries (keeping direct host for Flyway if needed) and configure container health/startup probes (`initialDelaySeconds` / `failureThreshold`) so orchestrators don't kill the backend prematurely during transient DB wake-ups.

---

## Feature 6: Interactive Chaos Simulator UX (Live Telemetry, Preview & 1-Click Monitor Link)

### 1. User Feedback & Friction Points (Sumeet's Review)
- Currently `/chaos` ([ChaosSimulatorPage.tsx](frontend/src/features/chaos/ChaosSimulatorPage.tsx)) shows 6 static fault mode cards and a copyable Target URL (`http://localhost:8080/api/v1/chaos/target`).
- **Two UX Gaps Identified:**
  1. **Static Appearance / No Live Feedback:** Users cannot visually tell on the `/chaos` page whether the simulator is actively receiving probes, how many hits occurred, or what exact response/status is being returned right now.
  2. **Manual Copy-Paste Friction:** Users shouldn't have to manually copy the target URL from `/chaos` and paste it into `+ New monitor` (or bounce back and forth between `/monitors` and `/chaos` to test).

### 2. Proposed Improvements
- **Guided 3-Step Beginner Walkthrough:**
  - Top-of-page interactive stepper checklist: **Step 1** (`Create Chaos Monitor` in 1 click) → **Step 2** (`Lock Baseline` showing `0/5 → 5/5` healthy check progress) → **Step 3** (`Inject Fault & Inspect Incident`). Each completed step ticks green and highlights the next action.
- **Visual Live Workflow, Hit Counter & Response Preview (`ChaosStateService.java` + `ChaosController.java` + `ChaosSimulatorPage.tsx`):**
  - Track lightweight in-memory counters (`totalHits`, `lastHitAt`, `lastStatusCode`, `lastLatencyMs`) when `/api/v1/chaos/target` is called, and return them via `GET /api/v1/chaos/state`.
  - Render a compact **Live Pipeline Flow** (`Chaos Target -> Monitor Check -> Drift Engine -> Incident & Alert`) with live hit/latency sparkline and a **Side-by-Side Diff Preview** (Healthy JSON vs Broken JSON highlighted in red).
- **Step-by-Step Failure Report Card (Deterministic First + Optional Gemini AI):**
  - Right on `/chaos`, show a plain-language summary of what broke (deterministic engine computes exact status/field diff with zero token cost) plus direct CTA buttons (**"Open Incident & Run Gemini AI Explanation"** or **"Reset to Healthy"**). Keep Gemini AI grounded on the deterministic diff rather than letting AI guess failures.
- **Direct Warning Banners (Fault Failure & AI Quota/Billing Status):**
  - Show an immediate inline warning banner on `/chaos` whenever the active target fails (`HTTP 500`, `SCHEMA_BREAK_*`, `NON_JSON_HTML`) with a direct link to the opened incident, plus a clear status/warning banner if Gemini AI quota/billing or API key fails (while clarifying that deterministic monitoring continues unaffected).
- **1-Click Monitor Linking & Quick Probe:**
  - Add a **"Create Chaos Monitor"** button (when none exists) or a **"Select Existing Monitor / Run Check Now"** control directly on `/chaos` so users can trigger a probe and see the resulting incident/drift badge without manual copy-paste.
- **Multi-Tenant Isolation (Before Public Launch):**
  - Scope chaos state per `userId` (instead of global `AtomicReference`) so concurrent users don't interfere with each other's tests.

---

## Feature 7: Secure Tenant-Isolated AI Assistant, Hybrid BYOK & AI Usage Repositioning

### 1. User Feedback & Product Direction (Sumeet's Review)
- Currently the left sidebar exposes **AI usage**, which tracks internal Gemini token counts, Redis cache hit rate, latency, and a hardcoded local USD estimate (not live Google Cloud Billing). For end-users, this tab can look confusing compared to an interactive assistant.
- **Sumeet's Goal:** Replace the main sidebar focus with a **Secure AI Assistant** that helps users understand PulseGuard and diagnose their own incidents — while keeping strict data privacy, zero secret leakage, and optional per-user API keys.

### 2. Mandatory Security & Data-Privacy Guardrails (Non-Negotiable)
- **Strict Tenant Isolation (Zero Cross-User Leak):** Every DB query and `pgvector` similarity lookup MUST filter strictly by the authenticated JWT's `userId` (`SecurityActor`), verifying ownership before assembling any prompt context.
- **Zero Owner / Platform Secret Exposure:** Never pass `.env` variables, server/owner API keys, decrypted monitor headers (`AesGcmCryptoService`), internal DB/Kafka/Redis URLs, admin/owner data, or hidden system prompts into model context or responses.
- **UI-Parity Least-Privilege Rule (Only What the User Can Already See):** The AI bot may ONLY read and discuss data already visible to that logged-in user in the UI — value-free schema diffs, HTTP status/latency history, their own monitor/incident records, and public PulseGuard usage guides (never raw HTTP response payloads or PII).
- **Prompt Injection Defense & Grounding:** Wrap user-controlled fields (monitor names, error codes, resolution notes) as untrusted data blocks, refuse out-of-scope or system-disclosure requests, and instruct the model never to fabricate backend root causes outside the observed diff/timeline.

### 3. Proposed UX, BYOK & Observability Plan
- **Scoped Dual-Mode Assistant:**
  1. **Incident Diagnostics Q&A:** Context-locked follow-up chat on an owned incident (strictly grounded on its value-free structural diff, check timeline, and the same user's resolved `pgvector` incidents).
  2. **PulseGuard Help / Guide Mode:** Explains Keep-Alive, Baseline Locking, Chaos Simulator, and Alert Channels in plain language for beginners.
- **Hybrid BYOK (Bring Your Own Gemini API Key):**
  - Keep a small free daily server-key allowance (e.g., `5–10` calls/day + 24h Redis cache) so beginners have zero-friction onboarding.
  - Add an optional **Settings -> Own Gemini API Key** field encrypted at rest via existing `AesGcmCryptoService` (AES-256-GCM, write-only/masked in UI, zero secret logging) for users who want their own quota/billing control.
- **Reposition `AI usage` (Keep Backend Observability):**
  - Preserve `ai_usage_logs` (token counts, latency, Redis cache hit rate) for cost control and engineering observability, move the panel under **Settings / Developer Stats**, and clearly label it as *"Estimated PulseGuard AI Activity (not live Google Cloud Billing)"*.

---

## Feature 8: OAuth2 Social Login (Google + GitHub via Spring Security OAuth2 Client) & Account Safety

### 1. Locked Architecture Choice (100% Free-Tier Safe, Zero Vendor Lock-In)
- **Authentication (`spring-boot-starter-oauth2-client`):**
  - Add Google OAuth2 and GitHub OAuth2 logins directly inside Spring Boot alongside existing email/password auth.
  - Custom `OAuth2SuccessHandler` verifies email from provider, upserts the user in existing Neon `users` table (Flyway migration for nullable `password_hash` + `oauth_provider` / `oauth_subject`), and issues existing **Nimbus JWT Access + rotating Refresh Tokens** (`AuthService`), redirecting to `/auth/callback` in React.
  - Optional future passwordless additions using existing stack: **Resend Email OTP / Magic Link** and **Spring Security 7.2 native Passkeys (WebAuthn)**.
- **Authorization (RBAC):**
  - Keep team/workspace roles (`OWNER / EDITOR / VIEWER`, Feature 4) strictly in Neon PostgreSQL + Spring Security (`SecurityActor` / `@PreAuthorize`) — decoupled from Google/GitHub login providers so unlimited users & roles stay free.
- **Optional User Profile & Hashed Recovery Code:**
  - Add a dedicated Profile/Account page where users manage account details and (optionally) generate a **SHA-256 hashed Recovery / Support Verification Code** (shown once, never stored in plaintext) as a secondary backup alongside Resend email password reset.

---

## AI Opinion & Suggestions (Proposed by AI — Not User-Requested)

> [!NOTE]
> **Attribution:** The ideas below are **AI-proposed opinions/suggestions** recorded for future evaluation — NOT direct user requirements from Sumeet. (Telegram alerting and WebSocket real-time alerts were explicitly excluded by Sumeet.)

1. **Public Status Pages & Embeddable SVG Uptime Badges (`/status/:slug`):**
   - *AI Opinion:* Gives users a shareable live uptime page and README badge, creating organic product visibility while doubling as a public reliability showcase.
2. **Automated AI Incident Post-Mortems (Post-Resolution):**
   - *AI Opinion:* After an incident is resolved, generate an optional grounded Markdown post-mortem summarizing the exact state timeline, value-free schema diff, and user resolution note.
3. **Historical Uptime & Incident Analytics (`7d / 30d / 90d`):**
   - *AI Opinion:* Build long-term uptime SLA %, p95 latency trend charts, and incident-frequency breakdowns on top of `check_rollups` so users can spot recurring degradation patterns.
4. **Expanded SSL/TLS Certificate Monitoring (Beyond Current Countdown):**
   - *AI Opinion:* PulseGuard already tracks basic `sslDaysRemaining` expiry in `StateMachineConsumer`; expanding this with configurable multi-stage alerts (`30d / 14d / 7d`) and certificate chain/issuer details makes TLS monitoring more actionable.
5. **Multi-Region Synthetic Probes & User-Journey Checks:**
   - *AI Opinion:* Run probes from multiple geographic regions (e.g., US / EU / Asia) to separate genuine global outages from single-region network glitches, and optionally chain multi-step API flows (e.g., login → fetch → verify schema).
6. **Canary / Post-Deploy Verification Checks:**
   - *AI Opinion:* Let CI/CD (GitHub Actions / deploy webhooks) trigger an instant PulseGuard schema-drift + latency gate right after a canary or production release so silent regressions are caught before full rollout.
7. **Server-Sent Events (SSE) for Instant Dashboard Push Updates (Lightweight Alternative to WebSockets):**
   - *AI Opinion:* Use Spring MVC `SseEmitter` (one-way HTTP stream over Java 21 Virtual Threads) to push new incidents and monitor state changes straight to the browser instead of waiting on 15-second TanStack Query polling — far lighter than bidirectional WebSockets while avoiding extra load on Upstash Redis or Aiven Kafka.
8. **Missing App Routes, Auth Lifecycle & UI/UX Production Basics (UI/AI Opinion):**
   - *Verified Missing Routes (`frontend/src/router.tsx`):*
     - **Public / Legal:** `/` Public Landing/Pitch page, `/privacy` & `/terms` (mandatory for Google OAuth production verification), `/status/:slug`, and a clean Footer (legal, contact/feedback, version).
     - **Auth Lifecycle:** `/auth/callback` (OAuth2), `/verify-email` (OTP/email check), `/forgot-password` & `/reset-password` (Resend), and a `GuestRoute` guard so logged-in users visiting `/login` or `/register` auto-redirect to `/monitors`.
     - **Account & Onboarding:** `/onboarding` (first-time setup), `/settings` or `/profile` (profile edit, password change, active sessions / sign out all devices, account delete, BYOK key, hashed recovery code), and `/invite/:token` (team invites).
     - **Error States:** Dedicated `404 Not Found` page (instead of silent `* -> /monitors` redirect), React **Error Boundary** (prevents white-screen crashes), and `/login?reason=expired` clear session-expiry banner.
   - *Verified Missing Frontend Polish (`frontend/index.html`, `index.css`, `public/`):*
     - **Branding & SEO:** `favicon.svg`/`ico`, OpenGraph & Twitter share cards (`og:title`, `og:description`, `og:image`), `robots.txt`, and mobile PWA `manifest.json`.
     - **UX Essentials:** Manual Dark/Light theme switcher button (CSS variables already support both), inline form validation polish, skeleton loaders, global Offline/Backend-Reconnecting banner, mobile responsive audit (diff & table overflow fixes), and Monitor/Incident `JSON`/`CSV` export.
     - **Optional Design Tooling (Mobbin Plugin):** Note that the Antigravity Marketplace **Mobbin** plugin (`antigravity-plugins-partners/plugin/mobbin`) exists as an optional tool for real-app screen patterns & responsive UI redesigns (or build a custom responsive-UI Antigravity skill later).

---

## Master Website Audit Gap Tracker (Verified Against `WEBSITE_MASTER_CHECKLIST.md`)

> **Scope Audited:** Part 1 (Universal Web App Core, §§1–8) + Module D1 (SaaS Web App). Modules A (Messaging), B (Social Media), C (Video Streaming), and D2 (E-Commerce) are `[-]` Not Applicable.
> **Already Implemented & Verified (`[x]`):** Rotating SHA-256 hashed refresh tokens, generic login errors, password min `8`/max `72` (`AuthDtos.java`), strict tenant ownership checks (`SecurityActor`), bounded LRU in-memory caches (`MAX_SEEN_EVENTS = 1024`), Redis distributed cache + mutation invalidation, TanStack Query cache clear on logout, explicit CORS allowlist, SSRF guard + AES-256-GCM + parameterized JPA, Flyway migrations, `/actuator/health`, OTLP metrics/traces, `ConfirmDialog` safeguards, and value-free PII stripping.

### `[P0]` Launch Blockers (`[ ]` Missing / `[~]` Needs Hardening)
1. `[~]` **Session Token Storage (`frontend/src/shared/store/authStore.ts`):** `accessToken` & `refreshToken` are currently persisted in `localStorage`. Move refresh token to an **`HttpOnly; Secure; SameSite=Lax/Strict` cookie** and keep `accessToken` in memory only.
2. `[ ]` **Auth Brute-Force Protection (`MutationRateLimitFilter.java`):** Rate limiter currently only guards JWT-authenticated requests. Add **per-IP + per-account rate limiting** (with `429` + `Retry-After` / progressive backoff) on `/api/v1/auth/login`, `/register`, and `/refresh`.
3. `[~]` **Password Hashing Cost (`NimbusSecurityConfig.java:63`):** Upgrade `BCryptPasswordEncoder(10)` to cost **`>= 12`** (or `Argon2id`) and enforce timing-safe comparison for future reset/OTP tokens.
4. `[ ]` **Email Verification & Password Reset Flows (`AuthController.java`, `router.tsx`):** Add `/verify-email` (hashed expirable token + resend cooldown) and `/forgot-password` + `/reset-password` (single-use hashed token, revoke all active sessions on reset, send Resend security email).
5. `[~]` **Security Headers & TLS/HSTS (`NimbusSecurityConfig.java`):** Explicitly configure `Content-Security-Policy`, `Strict-Transport-Security` (prod HTTPS), `Referrer-Policy`, `Permissions-Policy`, and `Retry-After` headers on `429` responses.
6. `[ ]` **Legal & Cookie Compliance (`/privacy`, `/terms`, Cookie Banner):** Add `/privacy`, `/terms`, and a granular Cookie Consent banner (block GA4/analytics until opt-in + footer "Cookie Settings" trigger).
7. `[ ]` **Error Boundaries & Fallback Pages (`router.tsx`, `main.tsx`):** Add React Error Boundary, real `404 Not Found`, `403`, and `500` fallback screens (replacing silent `* -> /monitors` redirect).
8. `[~]` **Async UI & Form UX (`frontend/src/features/**`):** Add layout-matched loading skeletons, global Offline/Reconnecting banner, password show/hide toggle + `autocomplete` attributes, unsaved-changes leave warning, and `320px` mobile overflow/tap-target (`>= 44px`) audit.
9. `[ ]` **Centralized Error Monitoring & DB Readiness:** Add frontend/backend crash tracking (e.g., Sentry / Grafana Faro), verify `/readyz` readiness probe (DB + Redis), and document Neon backup/restore test procedure.

### `[P1]` Production Essentials (`[ ]` / `[~]`)
1. `[ ]` **OAuth2 Social Login + Optional MFA/Passkeys:** Google & GitHub via `spring-boot-starter-oauth2-client` (PKCE + `state`/`nonce` + verified email) and optional TOTP/Passkeys + hashed recovery codes (see Feature 8).
2. `[ ]` **Account & Session Management (`/settings` / `/profile`):** Active sessions list (device/IP/last active, revoke single / "Sign out all devices"), self-serve account deletion, re-auth for password/email change, and `JSON`/`CSV` data export.
3. `[ ]` **Global Footer, Trust & Utility Pages:** Full footer (links, copyright, status, legal), `/security` + `/.well-known/security.txt`, Contact/FAQ pages, and email unsubscribe + `List-Unsubscribe` header on Resend emails.
4. `[ ]` **SEO, Metadata & Icons (`frontend/public/`, `index.html`):** Per-route `<title>`/`description`/`canonical` (`noindex` on private routes), OpenGraph + Twitter share cards, `robots.txt`, `sitemap.xml`, and full favicon/PWA icon set.
5. `[~]` **Accessibility (WCAG 2.1 AA) & Caching/Ops Polish:** Skip-to-main link, modal focus-trap/restoration, `prefers-reduced-motion`, route-level lazy code splitting (`React.lazy`), automated `npm audit` / Dependabot CI, DNS SPF/DKIM/DMARC for Resend custom domain, and Kafka DLQ + graceful `SIGTERM` shutdown verification.
6. `[ ]` **SaaS Team Controls (Module D1 — Phase B/C):** Workspace switcher, email invites with RBAC, scoped API keys (hashed + prefix-only), Activity/Audit logs, and interactive onboarding checklist (see Features 4 & 6).

### `[P2]` Polish & Scale
1. `[ ]` **Power UX & Scale:** Command Palette (`Cmd/Ctrl+K`), Changelog page, zero-FOUC Light/Dark/System theme toggle, locale/timezone formatting, JSON-LD structured data, CDN edge caching for public pages, and feature-flag kill switches / full CI-CD rollback workflow.

---

## Blocked / Cannot Upgrade Right Now — Explicit Constraints for Future AI Agents

> [!WARNING]
> **DO NOT attempt to implement or "fix" the items below automatically without checking with Sumeet first.** Each item is blocked by a concrete hosting, free-tier, domain, credential, or hardware constraint documented here so future AI agents understand *why* it was deferred.

| Item / Upgrade | Why It Cannot Be Done Right Now (Verified Constraint) | Unblock Condition |
| :--- | :--- | :--- |
| **24/7 Always-On Backend Hosting** | Free card-less PaaS hosts sleep on idle (Render `15m`, Koyeb `1h`), stopping `LeaseWorker` and Kafka consumers. Always-on free VMs (OCI/GCP/Fly.io) require a valid non-prepaid card or paid VPS (`$4–$7/mo`). | Sumeet provides card-backed VM (OCI/GCP) or paid VPS. |
| **Public Transactional Emails, SPF/DKIM/DMARC, Public Email Verify & Reset** | Resend Free sandbox (`onboarding@resend.dev`) only delivers to owner's email. Sending auth/alert emails to arbitrary public users requires a DNS-verified custom domain. | Sumeet connects a custom domain & verifies DNS in Resend. |
| **Production HTTPS, HSTS, `Secure` Cookies & Live Google/GitHub OAuth2** | Local dev runs on `http://localhost` (no TLS/domain), and Google OAuth production approval requires a live HTTPS domain, `/privacy` + `/terms`, and manually created OAuth Client ID/Secrets. | Domain + HTTPS deploy + OAuth credentials added to `.env`. |
| **Zero Cold-Start Neon Postgres (`suspend_timeout_seconds = -1`)** | Neon Free Tier enforces auto-suspend (~5 min idle), causing occasional slow wake-ups (observed `72.8s` after 18h idle; localhost uses 3×1m Hikari retry workaround in `application.yaml`). | Paid Neon plan or continuous 24/7 production worker traffic. |
| **Redis Streams / High-Frequency Redis Polling** | Upstash Redis Free Tier has a hard **`500,000 commands/month`** cap (throws errors if exceeded). Continuous `XREADGROUP` polling would exhaust quota quickly. | Stay on Aiven Free Kafka (or Spring events/Postgres outbox on tiny RAM); never use Upstash for Redis Streams. |
| **Multi-Region Probes, Edge CDN Caching & Paid Billing (Module D1 Billing)** | Requires multi-region cloud workers, production CDN, and merchant gateway/tax setup — premature during localhost / Phase A Pitch stage. | Phase C (Public Market Launch). |
| **Local Heavy Infrastructure (Keycloak, Self-Hosted Kafka/ELK, Local Docker on `C:`)** | Host machine `C:` drive has limited free space (`~16 GB`); all caches/Docker data must stay on `D:` drive and stateful services stay on cloud free tiers. | Keep auth in Spring Security + Neon; redirect any local tooling to `D:`. |
| **Explicitly Rejected by Sumeet (Do Not Propose/Add)** | **Telegram alerts**, **WebSocket push alerts** (use lightweight SSE if needed), **Spring Boot downgrade to EOL `3.3.x`/`3.5.x`**, and **Supabase Auth / Clerk** (vendor/project limits + duplicate user DB). | Owner explicitly reverses decision. |







