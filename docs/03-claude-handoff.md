# 03 — Next-Steps Handoff Guide (For Claude & Follow-Up Agents)

> **Project Status:** All **8 implementation phases** (`T001`–`T029`) in [`tasks.md`](../specs/001-silent-failure-monitor/tasks.md) plus `FR-020` mutation rate limiting are implemented and verified locally (`86/86` H2 Maven tests pass, `tsc --noEmit` + `vite build` pass, `45` commits on local `main`).

## What Is Done vs. Still Unverified

- **Done & Verified Locally:** Auth (Nimbus JWT + rotating refresh sessions), Monitor CRUD + `KEEP_ALIVE_10M` (`600s`), SSRF-guarded HTTP Prober (`1 MB` cap + TLS expiry), 4-state anti-flapping state machine, Value-free Schema AST + `N=5` baseline + drift classifier, Resend + Webhook alerts (`15m` Redis cooldown + Resilience4j CB), Chaos Simulator, global Scheduler Pause/Resume, optional Gemini `2.6.0` + `pgvector` RAG, React 19 UI + `router.tsx`, `UserRateLimiter`, and `backend/Dockerfile`.
- **Not Yet Verified at Live Runtime:** Live Neon PostgreSQL (`V1`–`V3` Flyway + `ddl-auto: validate`), live Upstash Redis, live Aiven Kafka, live Resend/Gemini calls, and end-to-end authenticated dashboard clicks in a browser against running backend `8080`.

---

## Priority Action Plan (Run in Order)

### 1. Live Neon Postgres & Cloud Smoke Check
1. Load environment variables from git-ignored `.env` into your shell (never print secrets or commit `.env` / `certs/ca.pem`).
2. Start the backend (`D:` Maven cache protected):
   ```powershell
   cd D:\codes\PulseGuard\backend
   $env:MAVEN_USER_HOME = "D:\software\Installed\.m2"
   .\mvnw.cmd spring-boot:run
   ```
3. Verify Flyway `V1`–`V3` migrations, `vector(768)` HNSW index (`PgVectorJavaType`), and Hibernate `ddl-auto: validate` succeed on Neon without errors, and check Upstash Redis + Aiven Kafka connectivity logs.

### 2. Live End-to-End Chaos, Drift & AI Walkthrough
Start frontend (`cd D:\codes\PulseGuard\frontend; npm run dev` on `:5173`) and test in Chrome/Playwright:
1. **Auth & Quota:** Register at `/register`, verify redirect to `/monitors`.
2. **Baseline Lock (`v1`):** Open `/chaos`, copy `/api/v1/chaos/target`, create a monitor for it, and click **Check Now** `5` times under `HEALTHY_JSON` to lock baseline `v1`.
3. **Silent Failure + AI:** Switch Chaos to `SCHEMA_BREAK_MISSING_FIELD`, click **Check Now**, inspect `/incidents/:id`:
   - Confirm `BREAKING` diff in `JsonSchemaDiffView`,
   - Trigger **AI Drift Explanation** (`GOOGLE_API_KEY`) and check `/ai-usage`,
   - Test **Accept New Baseline** (`v2`) and **Resolve Incident** (`resolutionNote` -> `pgvector` embedding).
4. **Alerts & Pause Toggle:** Configure a Resend email or Webhook channel in `/alerts`, send a test ping, then test the top-bar **Scheduler Pause/Resume** switch.

### 3. Optional Code Polish (Non-Blocking Nits)
- Populate `MonitorDetailDto.activeBaseline` and `recentRollups` directly inside `MonitorService.get(...)` (`MonitorDetailPage` currently fetches rollups from `/rollups`).
- Replace list-size filter in `SchedulerControlService.getStatus(...)` with a lightweight `countByUserIdAndPausedFalse(userId)` repository query.
- Optionally execute Reviewer Checklist items in [`architecture-security-quality.md`](../specs/001-silent-failure-monitor/checklists/architecture-security-quality.md).

### 4. Final Pre-Push Verification
```powershell
cd D:\codes\PulseGuard
git status --ignored -s   # Verify .env and certs/ are NOT staged
cd backend; $env:MAVEN_USER_HOME="D:\software\Installed\.m2"; .\mvnw.cmd -B test
cd ..\frontend; npm run typecheck; npm run build
cd ..; git push origin main
```

---

## Hard Constraints (Do Not Violate)

- **Storage (`C:` Drive Guard):** Always keep `MAVEN_USER_HOME=D:\software\Installed\.m2`, npm cache on `D:\software\Installed\npm-cache`, and any Docker volumes on `D:\DockerData`.
- **Stack Rules:** Spring Boot `4.2.0` (`tools.jackson.*` Jackson 3 + `@MockitoBean` only), React Router `8.5.4` (`"react-router"` imports only), `<= 250 LOC` per source file, zero raw payload/PII persistence, zero secrets logged or committed.
