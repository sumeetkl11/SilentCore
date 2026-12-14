---
applyTo: "backend/**"
---
# PulseGuard Backend Rules (Java 21 · Spring Boot 4.2.0 · Spring Security 7.2)

- **Packages & Imports:**
  - Jackson 3: `tools.jackson.databind.*` (NEVER `com.fasterxml.jackson.*`).
  - Web: `spring-boot-starter-webmvc` (NEVER `spring-boot-starter-web`).
  - Tests: `@MockitoBean` (NEVER `@MockBean`).
  - Security headers: `headers.permissionsPolicyHeader(...)` (NEVER `permissionsPolicy(...)`).
  - OAuth2 (Wave B5): `spring-boot-starter-security-oauth2-client`.
  - Resend (`4.33.0`): `CreateEmailOptions.builder().addHeader("List-Unsubscribe", ...)`.
  - Gemini (`2.6.0`): `GenerateContentConfig.builder().systemInstruction(...).maxOutputTokens(...)`.
- **Critical Guardrails:**
  - `SsrfGuard.java`: Any Chaos URL path change must keep strict UUID regex and zero query/fragment/`..` traversal.
  - `MonitorService.java` is `243` LOC — do NOT add methods here; use sibling services (`MonitorBatchService`, etc.).
  - Flyway: Never modify `V1`–`V3`. New migrations start at `V4__...`, `V5__...`, `V6__...`.
  - Maven on Windows: Always set `$env:MAVEN_USER_HOME = 'D:\software\Installed\.m2'` and run `.\mvnw.cmd -B test` from `D:\codes\PulseGuard\backend`.
