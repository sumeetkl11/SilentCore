# Quickstart & Validation Guide: PulseGuard (`001-silent-failure-monitor`)

> **Stage Boundary:** Do NOT download or install anything until you decide to transition from **Documentation** -> **Setup & Verification** -> **Coding**. When you are ready for Setup, follow Section 1 first so your `C:` drive (`16.31 GB` free) stays protected.

---

## 1. Mandatory `D:`-Drive Storage Protection (Before Installing Docker or Building)

Your host has `16.31 GB` free on `C:` and `203.75 GB` free on `D:`. Keep all heavy artifacts on `D:`:

1. **Project Workspace:** Already located at `D:\codes\PulseGuard` (keeps `target/` and `node_modules/` off `C:`).
2. **Maven Cache Redirection (`D:\caches\.m2`):** Configure `%USERPROFILE%\.m2\settings.xml` with `<localRepository>D:/caches/.m2/repository</localRepository>` before running `./mvnw.cmd` for the first time (saves ~1–1.5 GB on `C:`).
3. **npm Cache Redirection (`D:\caches\npm-cache`):** Run `npm config set cache "D:\caches\npm-cache"` before `npm install` (saves ~0.5–1 GB on `C:`).
4. **Local Docker Desktop Storage Redirection (When You Install Docker Later):**
   - Immediately after installing Docker Desktop -> open **Settings -> Resources -> Advanced -> Disk image location** and change it to **`D:\DockerData`**, then click **Apply & Restart**.
   - Because PostgreSQL (Neon), Redis (Upstash), and Kafka (Aiven) run on cloud free tiers, you do NOT need multi-gigabyte local DB/Kafka containers. Docker on `D:\DockerData` is used only for building/testing the PulseGuard container image or running optional local `grafana/otel-lgtm`.

---

## 2. Cloud Free-Tier Credentials Checklist (`.env` Variables)

Copy `.env.example` to `.env` (never committed to Git) during the Setup phase:

- **Neon Free (`PostgreSQL + pgvector`):** `NEON_JDBC_URL` (`jdbc:postgresql://.../neondb?sslmode=require`), `NEON_USERNAME`, `NEON_PASSWORD`
- **Upstash Redis Free (TLS Required):** `UPSTASH_REDIS_URL` (`rediss://default:<password>@<endpoint>:6379`)
- **Aiven Free Kafka (`SASL_SSL` enabled in Console):** `AIVEN_KAFKA_BOOTSTRAP`, `AIVEN_KAFKA_USERNAME`, `AIVEN_KAFKA_PASSWORD`, `AIVEN_KAFKA_TRUSTSTORE_PATH`
- **Security Keys (32-byte random secrets):** `PULSEGUARD_JWT_SECRET`, `PULSEGUARD_HEADERS_AES_KEY_BASE64`
- **Resend Personal Email Alerts:** `RESEND_API_KEY` (`re_...`), `RESEND_FROM_EMAIL` (`onboarding@resend.dev` for personal inbox alerts)
- **Optional Grounded AI (Gemini):** `GOOGLE_API_KEY` (leave empty to verify 100% deterministic non-AI mode)
- **Optional Grafana Cloud OTLP:** `OTEL_METRICS_URL`, `OTEL_TRACES_URL`, `OTEL_AUTH_HEADER`

---

## 3. Running & Verifying Locally (Post-Coding Validation)

1. **Deterministic Unit & Slice Tests (Zero Docker / Zero Cloud Keys Needed):**
   - Backend: `cd D:\codes\PulseGuard\backend; .\mvnw.cmd test` -> Expect `BUILD SUCCESS` across SSRF Guard, AES-GCM Crypto, Schema Inference, Drift Classifier, and Anti-Flapping State Machine tests.
   - Frontend: `cd D:\codes\PulseGuard\frontend; npm run typecheck; npm run build` -> Expect `0` TypeScript errors and clean Vite `dist/` bundle.
2. **Start Application (Side-Project Dev Session):**
   - Backend (`http://localhost:8080`): `cd D:\codes\PulseGuard\backend; .\mvnw.cmd spring-boot:run`
   - Frontend (`http://localhost:5173`): `cd D:\codes\PulseGuard\frontend; npm run dev`

---

## 4. End-to-End Acceptance Validation Scenarios

1. **Scenario A — 10-Minute Keep-Alive & Anti-Flapping (`US1`):**
   - Register/login on `http://localhost:5173`, add your personal deployed site URL with preset **`KEEP_ALIVE_10M`** (`600s`) and a custom secret header `x-api-key: test-secret`.
   - Confirm response masks header values (`["x-api-key"]` only) and "Check Now" records `UP`, latency, and SSL expiry days.
   - Try adding `http://169.254.169.254/latest/meta-data` or `http://127.0.0.1:6379` -> Confirm RFC 7807 `400/422 SSRF_BLOCKED` rejection.
2. **Scenario B — Silent `200 OK` Schema Drift & Personal Resend Email (`US2` + `US3`):**
   - Add a monitor pointing to the built-in Chaos target (`/api/v1/chaos/target` via your public/allowed dev host toggle) and run 5 healthy checks (`HEALTHY_JSON`) -> Confirm baseline v1 locks (`active = true`).
   - Add your personal email in **Alert Channels** (`RESEND_EMAIL`) and test delivery.
   - Switch Chaos Simulator to **`SCHEMA_BREAK_MISSING_FIELD`** (returns `200 OK` with `tracking_id` omitted) and trigger a check -> Confirm `BREAKING` drift incident opens with exact `$.data.tracking_id` diff and **1** Resend email arrives (subsequent checks within 15m show `SUPPRESSED_COOLDOWN`).
   - Click **Accept New Baseline** -> Confirm baseline increments to v2 and next check turns healthy.
3. **Scenario C — Grounded Gemini Explainer, Incident Memory & Scheduler Pause (`US4` + `US5`):**
   - With `GOOGLE_API_KEY` set, inspect the `BREAKING` incident -> Confirm structured AI explanation cites `$.data.tracking_id`, logs tokens/cost in `/ai/usage`, and after resolving with a note, surfaces that note on the next similar drift incident.
   - Toggle **Background Scheduler -> PAUSED** in the top bar before closing your session -> Confirm `0` background probes run while idle, keeping Neon/Upstash/Aiven free quotas untouched.
