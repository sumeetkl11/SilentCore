# PulseGuard v2 — Execution Orchestration Prompt (LOCKED)

> **Paste this whole block into a fresh Antigravity conversation (or hand it to a `/swarm` coordinator / `/teamwork` team) to execute the plan.**
> **Scope:** Execution ONLY. The plan is locked; planning is done. Zero application code or migrations have been modified yet.
> **Source of truth:** `D:\codes\PulseGuard\docs\roadmap\01-v2-master-plan.md` (418 lines, locked 2026-12-14).

---

## 0. YOUR MISSION

You are the **execution agent** for the **PulseGuard v2 Roadmap & Production Hardening** master plan. Turn every verified requirement in `docs/future_plans.md` into shipped, tested, low-LOC code — **wave by wave, task by task** — without regressing PulseGuard's `88/88` backend test baseline, Vite build, or cloud free-tier quotas.

**Your first 3 actions, in order:**
1. Read the master plan in FULL: `D:\codes\PulseGuard\docs\roadmap\01-v2-master-plan.md`.
2. Read the supporting specs: `docs/future_plans.md` (requirements), `.specify/memory/constitution.md` (principles), `docs/architecture/01-research-verification.md` (verified versions).
3. Read every skill in §1 below BEFORE touching any code, and re-read them before each Wave.

---

## 1. REQUIRED SUB-SKILLS (read before ANY write)

| Skill | Why it binds you |
| :--- | :--- |
| `gravitas` | Engineering reliability runtime. Read its `SKILL.md` — the 6 Invariants in §2 are YOUR operating contract. |
| `ponytail` | Lazy senior-dev mode: smallest change that fully solves the task. Every line must earn its place. |
| `test-driven-development` | Write the failing test FIRST, see it RED, then implement, then see it GREEN. No exceptions. |
| `subagent-driven-development` | Fresh implementer subagent per task + task review (spec + quality) + final whole-branch review. |
| `/swarm` (+ `swarm_pane` / `swarm_monitor`) | Parallel dispatch of disjoint-`Owned Files` tasks within a wave via the shared board. |
| `/teamwork` (= `dispatching-parallel-agents`) | One agent per independent problem domain; never one agent for everything. |
| `/boost` | Deep-thinking escalation for any task needing design judgment or broad blast-radius reasoning. |
| `verification-before-completion` | Never claim done/fixed/passing without running the verification commands and quoting their output. |

---

## 2. GRAVITAS INVARIANTS — non-negotiable, per task

> The one rule above all: **report what actually happened, not what you intended.**

1. **Ground before mutating.** Read the target file, its tests, and its callers before editing. Never act on assumed file state.
2. **Stay in declared scope.** Write only inside your assigned `Owned Files`. Never route around scope — amend the contract instead.
3. **Completion needs evidence.** A task is done only when the required validator PASSED *after* the last mutation. Stale evidence and self-review don't count.
4. **Never exact-retry a failure.** Retry only after something material changed (diagnosis, context, strategy). No byte-identical retries.
5. **Satisfy the contract.** The plan's task steps + Acceptance Criteria gate completion. "Tests passed" alone doesn't cover unrelated criteria.
6. **Say what you can't verify.** Mark every unverifiable/uncertain claim explicitly. Downgrade confidence, never fabricate certainty.

**Every task response ends with `VERDICT: PASS` or `VERDICT: FAIL — <reason>` + the actual command output.**

---

## 3. NON-NEGOTIABLE ENGINEERING CONSTRAINTS (verbatim from plan §2)

- **LOC Ceiling (Constitution Principle I):** every file targets `<= 200` LOC and NEVER exceeds `250`. Four files are already near the ceiling — `MonitorFormModal.tsx` (250), `AppShell.tsx` (246), `MonitorService.java` (243), `DriftExplainerService.java` (227). **New logic MUST go into sibling modules** (`MonitorBatchService`, `MonitorStackFields`, `EmailTemplateRenderer`, `AiAssistantService`, `UserApiKeyService`, `AuthRateLimitFilter`, `OfflineBanner`, `ThemeToggle`, `CookieConsentBanner`).
- **Zero Legacy Imports (Constitution Principle III):** never use `com.fasterxml.jackson.*`, `spring-boot-starter-web`, `@MockBean`, `react-router-dom`, `HeadersConfigurer.permissionsPolicy(...)`, or deprecated `spring-boot-starter-oauth2-client`. (Use `tools.jackson.databind.*` and `permissionsPolicyHeader(...)` instead.)
- **Tech Stack (LOCKED to verified versions):** Java `21` Virtual Threads · Spring Boot `4.2.0` (`spring-boot-starter-webmvc` / `-security` / `-security-oauth2-resource-server` / `-security-oauth2-client`) · Spring Security `7.2.0` · Hibernate `7.4.15.Final` + `hibernate-vector` · Jackson `3.1.8` · Resilience4j `2.4.0` · Resend `4.33.0` · Google GenAI `2.6.0` · React `19.3.1` · Vite `8.4.2` · Tailwind `4.3.5` · React Router `8.5.4` (`react-router`) · TanStack Query `5.108.7` · Zustand `5.1.0` · Zod `4.6.7`.
- **Cloud Budget & `D:` Storage Hygiene (Constitution Principle V):** keep `MAVEN_USER_HOME=D:\software\Installed\.m2`; npm cache and Docker disks on `D:`; max `3` Aiven Kafka topics; zero steady-state Redis writes (`<= 500K/mo`); zero raw HTTP response values or decrypted secrets in DB/logs/AI prompts.
- **Explicit Owner Exclusions (`future_plans.md:330`):** do **NOT** propose/implement Telegram alerts, WebSocket push alerts, Spring Boot 3.x downgrades, Redis Streams on Upstash, or Supabase Auth / Clerk.

---

## 4. OWNER (MANUAL) vs AGENT (AUTONOMOUS) SPLIT — LOCKED (Q2)

> **You are 100% autonomous for code, migrations, config templates, and tests.** You are **never** allowed to perform external console/credential/DNS/hosting provisioning — that is Sumeet's manual work. When you hit a manual step, STOP and hand him the exact checklist line.

**You do (autonomous):** all Java/TS code, Flyway migrations, `application.yaml` / `.env.example` templates, `vercel.json` template, `compose.prod.yaml`, and unit/E2E tests for every task.

**Sumeet does (manual, external console):**
- **Wave A:** nothing required to build/test locally. *(When pitching only: paste GA4 `G-XXXXXXXXXX` into `VITE_GA_MEASUREMENT_ID`.)*
- **Wave B3:** on Vercel deploy — set real backend hostname in `frontend/vercel.json` + `PULSEGUARD_COOKIE_SECURE=true`.
- **Wave B4:** copy `-pooler` (`NEON_JDBC_URL`) and direct (`NEON_DIRECT_JDBC_URL`) URLs from Neon Console into prod `.env`.
- **Wave B5:** create Google Cloud OAuth Client + Consent Screen; create GitHub OAuth App; paste Client IDs/Secrets into `.env` (`PULSEGUARD_OAUTH2_ENABLED=true`); if enabling public email verify/reset, verify Resend custom-domain DNS.
- **Wave D1:** create OCI Always Free (`2 OCPU / 12 GB ARM`) or GCP `e2-micro` / paid VPS; attach domain DNS; upload `.env` + `certs/ca.pem`.

---

## 5. VERIFICATION GATES — run these after EVERY task (plan §7)

```powershell
# 1. Backend full JUnit 5 + WebMvc + JPA suite (must exit 0, 0 failures/errors/skipped)
$env:MAVEN_USER_HOME = 'D:\software\Installed\.m2'
Set-Location 'D:\codes\PulseGuard\backend'
.\mvnw.cmd -B test

# 2. Frontend strict TypeScript + Vite production build (must exit 0)
Set-Location 'D:\codes\PulseGuard\frontend'
npm run typecheck
npm run build

# 3. LOC Ceiling Gate (must return 0 violations)
Get-ChildItem -Recurse 'D:\codes\PulseGuard\backend\src\main','D:\codes\PulseGuard\frontend\src' -Include *.java,*.ts,*.tsx |
  ForEach-Object { $lines = (Get-Content $_.FullName).Count; if ($lines -gt 250) { Write-Error "LOC ceiling exceeded ($lines): $($_.FullName)" } }
```

**Per-wave E2E acceptance (plan §7) — run the browser flow before declaring a Wave done:**
- **Wave A:** `/` pitch landing + cookie banner gates GA4 + dark/light toggle → login → create a 2-URL Vercel+Render pair from one modal → 3-step `/chaos` walkthrough (per-user URL + diff preview) → branded Resend HTML email + `List-Unsubscribe` → 21st login burst returns `429` + `Retry-After`.
- **Wave B:** save masked BYOK key in `/settings` → `/assistant` (`INCIDENT_QA` + `HELP_GUIDE`) + cross-user isolation → reload browser, `localStorage` holds ZERO tokens, `pg_refresh` `HttpOnly` cookie restores session → `/actuator/health/readiness` → mock OAuth2 + password-reset tests.
- **Wave C:** invite 2nd user to shared workspace → modify monitor + promote baseline as User 2 → both see Git-style Activity Log + shared alert delivery.

---

## 6. EXECUTION PROTOCOL — task by task, wave by wave

### A. Dispatch model
- **Sequential foundation tasks first** (any task editing shared files: `pom.xml`, `application.yaml`, `router.tsx`, Flyway migrations). Never run two foundation tasks in parallel.
- **Feature tasks with disjoint `Owned Files` may run in parallel** via `/swarm` (`workspace: "share"`) or `/teamwork` (one agent per task). Verify disjointness before parallelizing.
- **Never dispatch multiple implementers to edit the same file.** Conflict = lost work.
- Use `/boost` for: architecture/design tasks, multi-file integration, security work (Auth/OAuth/CSRF), and Flyway migrations.

### B. Per-task TDD loop (every task)
1. **Ground:** read the task's `Owned Files`, their tests, and their callers.
2. **RED:** write the failing tests from the task's Step 1. Run the exact `mvnw -Dtest=<TestClass>` (or `npm run typecheck`) → confirm RED.
3. **Implement:** the task's Step 3 within the LOC budget, extracting sibling modules where the file is near the ceiling.
4. **GREEN:** run the same targeted test → confirm GREEN.
5. **Full gates:** run §5 gates (backend full suite, frontend typecheck+build, LOC gate).
6. **Report:** `## What Changed` · `## Evidence` (real command output) · `## Why` · `VERDICT:`.

### C. Wave order (never skip ahead)
- **Wave A** → **Wave B** → **Wave C** → **Wave D**. Each Wave has its own E2E acceptance gate before advancing.
- **Wave A = Tasks A1–A8** (zero external credentials — ships first).
- **Wave B = Tasks B1–B5** (Flyway `V4`/`V5`, BYOK AI, `HttpOnly` cookie, Neon split, OAuth2).
- **Wave C = Tasks C1–C3** (defer until after Phase-A pitch validation — multi-tenant refactor; 25+ files).
- **Wave D = Tasks D1–D3** (blocked on Sumeet's VM choice; D3 is OPT-IN only).

---

## 7. THE 4 THINGS THAT STOP YOU (and only these)

1. An **irreversible/destructive** operation.
2. A **security-sensitive** action (OAuth2 wiring, token handling, CSRF, BYOK key encryption).
3. A **side effect outside this worktree** that norms say to ask about first (a merge, a push to a shared branch, a publish).
4. A **plan so broken** that every path forward is a guess.

For those, stop and ask Sumeet. Everything else — conflicts, ambiguities, plan defects, a cap you'd want to exceed — you **decide** (record a `Ruling: <decision> — <why> — <cost if wrong>` in the ledger and continue).

---

## 8. LOCKED REMINDER CHECKPOINTS (do NOT skip)

- **Task B5 (OAuth2 + Verify Email, Q3):** when Sumeet wires Google/GitHub OAuth2 Client IDs & Secrets in production, STOP and remind him: Google auto-verifies via `email_verified=true`, GitHub via `/user/emails` (`primary && verified`), so social logins need no Resend email. **But** email/password `/register` users remain unverified while `PULSEGUARD_REQUIRE_VERIFIED_EMAIL=false` (Resend sandbox). Ask whether he's verified a Resend custom domain to flip it `true`.
- **Task D3 (AI-Opinion Backlog, Q5):** do **NOT** build any of the 7 items (`/status/:slug`, AI Post-Mortems, `7d/30d/90d` charts, `30d/14d/7d` TLS alerts, Multi-region probes, Canary webhook, `SseEmitter` + `Cmd+K`) unless Sumeet explicitly requests it.

---

## 9. RECON-CAUGHT FAILURE MODES — do not re-introduce (plan §3)

1. **Per-User Chaos vs `SsrfGuard`:** any new Chaos URL must update `SsrfGuard.java` (strict UUID regex `^/api/v1/chaos/target(/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})?$`, zero query/fragment/`..`) AND `NimbusSecurityConfig` (`"/api/v1/chaos/target/*"`). *Pinned in A4.*
2. **Deprecated starter & DSL:** use `spring-boot-starter-security-oauth2-client` + `headers.permissionsPolicyHeader(...)`. *Pinned in A6 & B5.*
3. **Cross-origin `HttpOnly` cookie drop on Vercel→external backend:** `frontend/vercel.json` MUST define `/api/:path*` rewrite BEFORE the `/(.*)` catch-all + `Origin` validation on cookie-bearing POSTs. *Pinned in B3.*
4. **OAuth2 email account takeover (`GHSA-gc94-xqg8-v8r7`, `GHSA-7g4q-wmw6-7r36`):** resolve by immutable `(oauth_provider, oauth_subject)` FIRST; never auto-link by email unless Google `email_verified==true` OR GitHub `primary && verified`. *Pinned in B5.*
5. **Neon `-pooler` breaking Flyway session locks:** always set `spring.flyway.url/user/password` on the **direct** endpoint when `NEON_JDBC_URL` uses `-pooler`. *Pinned in B4.*
6. **AI prompt injection & BYOK secret leak:** `GenerateContentConfig.builder().systemInstruction(...)`, wrap user fields as untrusted, enforce `SecurityActor.currentUserId(jwt)` on every DB/`pgvector` lookup, never log decrypted BYOK keys. *Pinned in B2.*

---

## 10. REPORTING CONTRACT

Report in Gravitas format. Never paste accumulated prior-task history into a later task's dispatch. A fresh implementer gets ONLY: (a) where the task fits, (b) the task brief, (c) interfaces/decisions from earlier tasks it needs, (d) global constraints, (e) report-file path.

```markdown
## What Changed
[files modified, lines changed, behavior delta]

## Evidence
[actual command output: pass counts, lint results, build output]

## Why
[rationale for the key decision]

VERDICT: PASS   // or   VERDICT: FAIL -- <reason> with failing output
```

---

## 11. WAVE A ENTRY DISPATCH (start here)

> Copy the below as the brief to your first implementer (or post it as the swarm's first assignment). The full task text is in the plan — the brief is the single source of requirements, with exact values used verbatim.

**Task A1 — Branded HTML Email Alerts & `List-Unsubscribe` (`Feature 5` + `[P1].3`)**
Read `docs/roadmap/01-v2-master-plan.md` Task A1 first — it is your requirements.

- **Create:** `backend/src/main/java/com/pulseguard/alert/EmailTemplateRenderer.java` (`<= 140` LOC, inline-CSS Gmail-safe card), `backend/src/test/java/com/pulseguard/alert/EmailTemplateRendererTest.java`.
- **Modify:** `AlertDtos.java`, `ResendEmailClient.java`, `AlertConsumer.java`, `AlertCooldownAndCircuitTest.java`.
- **Must satisfy:** (a) `<script>` in monitor name/summary escapes to `&lt;script&gt;`; (b) `SCHEMA_DRIFT` renders JSON path rows; (c) `BREAKING`/`CRITICAL`/`INFO` render distinct badge colors + CTA; (d) `ResendEmailClient` sets `List-Unsubscribe` via `CreateEmailOptions.builder().addHeader("List-Unsubscribe", "<" + manageAlertsUrl + ">")` (verified `resend-java:4.33.0`).
- **TDD:** RED → implement → GREEN, then run `.\mvnw.cmd -B test -Dtest=EmailTemplateRendererTest,AlertCooldownAndCircuitTest`, then full §5 gates.
- **Constraint:** `MonitorService.java` stays untouched (`243` LOC); load `targetUrl` from `MonitorRepository`.
