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



