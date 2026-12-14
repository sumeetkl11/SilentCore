# PulseGuard — GitHub Copilot & Multi-Model Operating Rules

You are working on **PulseGuard**. Read ONLY what you need for the **single task** requested. Never improvise architecture or drift from the locked plan.

## 1. Session Workflow (Anti-Context-Loss)
1. **One task per chat:** Execute ONLY the single task requested (e.g., `Task A1`). Do not start the next task in the same chat.
2. **Ground first:** Read `docs/roadmap/progress.md` (current state) and ONLY the requested task section in `docs/roadmap/01-v2-master-plan.md`.
3. **Read before edit:** Read every target file, its tests, and its callers before modifying anything. Never guess symbol names or file contents.
4. **Smallest change (`ponytail`):** Implement the smallest clean change that satisfies the task. No speculative abstractions or unrequested features.
5. **TDD & Verify:** Write failing tests first (RED), implement, then run the verification gates below (GREEN) after your final edit.
6. **Update ledger:** Mark the completed task in `docs/roadmap/progress.md` with test counts and stop.

## 2. Hard Engineering Invariants
- **LOC Ceiling (CRITICAL):** Every `.java`, `.ts`, `.tsx` file MUST stay `<= 250` LOC (target `<= 200`).
  - Already near ceiling: `MonitorFormModal.tsx` (250), `AppShell.tsx` (246), `MonitorService.java` (243), `DriftExplainerService.java` (227).
  - **NEVER** bloat these files — extract new logic into sibling modules as specified in `01-v2-master-plan.md`.
- **Owned Files Only:** Only create/modify files listed in the active task's `Owned Files`.
- **Zero Legacy Imports:**
  - NO `com.fasterxml.jackson.*` -> use `tools.jackson.databind.*` (Jackson 3.1.8)
  - NO `spring-boot-starter-web` -> `spring-boot-starter-webmvc` (Spring Boot 4.2.0)
  - NO `@MockBean` -> `@MockitoBean`
  - NO `react-router-dom` -> `"react-router"` (React Router 8.5.4)
  - NO `HeadersConfigurer.permissionsPolicy(...)` -> `permissionsPolicyHeader(...)` (Spring Security 7.2)
  - NO deprecated `spring-boot-starter-oauth2-client` -> `spring-boot-starter-security-oauth2-client`
- **Security & Privacy:** Never read or print `.env` (use `.env.example`). Never log raw HTTP response bodies, decrypted secrets, or BYOK API keys.
- **Explicit Exclusions:** Do NOT add Telegram alerts, WebSocket push alerts, Spring Boot 3.x, Redis Streams, or Supabase/Clerk. Do NOT build Wave D3 items unless explicitly asked.
- **Manual Owner Boundary:** Never attempt cloud/DNS/OAuth console provisioning (OCI/GCP, Vercel, Neon, Google/GitHub OAuth, Resend DNS). Flag them for the user per plan §4.

## 3. Mandatory Verification Commands (PowerShell, Windows)
Run after EVERY task before claiming completion:
```powershell
$env:MAVEN_USER_HOME = 'D:\software\Installed\.m2'
Set-Location 'D:\codes\PulseGuard\backend'; .\mvnw.cmd -B test
Set-Location 'D:\codes\PulseGuard\frontend'; npm run typecheck; npm run build
Get-ChildItem -Recurse 'D:\codes\PulseGuard\backend\src\main','D:\codes\PulseGuard\frontend\src' -Include *.java,*.ts,*.tsx |
  ForEach-Object { $l = (Get-Content $_.FullName).Count; if ($l -gt 250) { Write-Error "LOC > 250 ($l): $($_.FullName)" } }
```
Report ONLY observed file paths, symbol names, and actual command output from this session.
