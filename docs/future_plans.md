# SilentCore Roadmap — Pending Work

> **Last Updated:** 2026-12-15 (`main` @ `00cd14e`, `133/133` backend tests passing)
> **Live Stack:** Frontend `https://silentcore-ops.vercel.app` · Backend `https://pulseguard-api-5bv1.onrender.com` (Render + `cron-job.org` 10m keep-alive)

---

## 1. Pending Task (Next Focus)
- [ ] **Google & GitHub OAuth2 Integration:** Create Google Cloud Web OAuth Client + GitHub OAuth App using `https://silentcore-ops.vercel.app/api/v1/auth/oauth2/callback/google` and `.../github`, add Client IDs/Secrets to Render env vars, and set `PULSEGUARD_OAUTH2_ENABLED=true`.

---

## 2. Hard Constraints & Explicit Exclusions
- **Storage Hygiene:** Keep Maven cache (`D:\software\Installed\.m2`), npm caches, and Docker disks on `D:` drive (never bloat `C:`).
- **Free-Tier Guardrails:** Max `3` Aiven Kafka topics; zero steady-state Upstash Redis writes (`<= 500K/mo`); zero raw HTTP response payloads or decrypted secrets in DB/logs/AI prompts; every source file `<= 250` LOC.
- **Explicitly Excluded by Sumeet:** Do **NOT** add Telegram alerts, bidirectional WebSocket push alerts (use SSE), Spring Boot 3.x downgrades, Redis Streams on Upstash, or Supabase Auth / Clerk.