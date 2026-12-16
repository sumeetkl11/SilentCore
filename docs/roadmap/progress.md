# PulseGuard v2 Execution Progress Ledger

> **Purpose:** Prevents context loss across fresh VS Code Copilot / multi-model sessions.
> **Rule:** Update ONLY the row for the task you just completed and verified. Never skip waves.
> **Master Plan:** `docs/roadmap/01-v2-master-plan.md`

## Baseline
- **Planning Status:** Locked (`2026-12-14`), zero application code modified yet.
- **Last Verified Baseline:** `88/88` backend tests passing, frontend build green.

## Wave A — Zero-Blocker Core UX, `[P0]` Security & Phase-A Pitch
| Task | Title | Status | Commit / Notes |
| :--- | :--- | :--- | :--- |
| **A1** | Branded HTML Email Alerts & `List-Unsubscribe` | `DONE` | PulseGuard -> SilentCore rebrand. All email headers/footers updated. |
| **A2** | Batch Multi-Endpoint Monitor Creation Backend (`POST /api/v1/monitors/batch`) | `TODO` | |
| **A3** | Paired Frontend + Backend Keep-Alive Modal UI | `TODO` | Depends on A2 |
| **A4** | Per-User Chaos Isolation, Telemetry & `SsrfGuard` UUID Allowlist | `TODO` | |
| **A5** | Interactive 3-Step Chaos Studio UI | `TODO` | Depends on A4 |
| **A6** | `[P0]` Auth Brute-Force Rate Limiter, `BCrypt(12)` & Security Headers | `TODO` | |
| **A7** | Frontend `[P0]` Routes, Pitch Landing, Legal, ErrorBoundary, 404, Theme, Export | `DONE` | Brand rename: all 19 frontend UI files + HTML/PWA updated. Rebrand complete. |
| **A8** | Consent-Gated GA4 SPA Analytics + SEO/OpenGraph | `TODO` | Can pair with A7 |

## Wave B — Secure AI Assistant + BYOK, `HttpOnly` Cookie, Neon Split & OAuth2
| Task | Title | Status | Commit / Notes |
| :--- | :--- | :--- | :--- |
| **B1** | Flyway `V4` + Encrypted BYOK Gemini Key & Daily Quota | `TODO` | |
| **B2** | Tenant-Isolated Dual-Mode AI Assistant + Settings AI Usage | `TODO` | Depends on B1 |
| **B3** | `HttpOnly` Refresh Cookie, `Origin` CSRF, Active Sessions & `vercel.json` | `TODO` | |
| **B4** | Neon `-pooler` / Direct Flyway Split & `/actuator/health/readiness` | `TODO` | |
| **B5** | Flyway `V5`, Email Verify/Reset, Recovery Code & Conditional OAuth2 | `TODO` | **Checkpoint:** Remind owner about `PULSEGUARD_REQUIRE_VERIFIED_EMAIL` |

## Wave C — Grouped Dashboards & Collaborative Team Workspaces
| Task | Title | Status | Commit / Notes |
| :--- | :--- | :--- | :--- |
| **C1** | Monitor Groups Rollup Cards (`V6`) | `TODO` | |
| **C2** | Workspaces, RBAC Members & Git-Style Activity Log Backend (`V6`) | `TODO` | |
| **C3** | Workspace Switcher, Invites & Team Activity Feed UI | `TODO` | Depends on C2 |

## Wave D — Hosting Ops & Opt-In Backlog
| Task | Title | Status | Commit / Notes |
| :--- | :--- | :--- | :--- |
| **D1** | Production VM Hosting (`compose.prod.yaml`, Caddy, `-Xmx512m`) | `BLOCKED_MANUAL` | Owner picks OCI/GCP/VPS |
| **D2** | Phase-C Public Quotas & Crash Reporting | `TODO` | |
| **D3** | Opt-In AI-Opinion Backlog (7 items) | `DEFERRED` | Do NOT build unless explicitly asked |