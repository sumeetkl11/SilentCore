# 01 — Research, Live Verification & Architecture Lock (`PulseGuard`)

> **Status:** **LOCKED SINGLE SOURCE OF TRUTH** (Phases 0–3 Complete — Approved for Stage 2 Spec Kit Compilation)  
> **Verification Date:** December 12, 2026  
> **Verification Sources (`gravitas` Grounded):**
> 1. **Context7 Live Documentation Feeds (`context7.com/<org>/<repo>/llms.txt`)** extracted live via `tavily_extract` (`spring-projects/spring-boot`, `remix-run/react-router`, `tanstack/query`, `pmndrs/zustand`, `resilience4j/resilience4j`, `resend/resend-java`, `hibernate/hibernate-orm`, `websites/deepwiki_googleapis_java-genai`). *(Note: The local `context7_context7` MCP OAuth token was unauthenticated in Agent Settings -> Customizations; public Context7 `llms.txt` endpoints provided live official Context7 corpus coverage directly.)*
> 2. **Official Google Gemini API Docs MCP** (`gemini_search_docs` / `gemini_get_doc`).
> 3. **Tavily Live Web Search** (Maven Central releases, EOL dates, 2026 cloud free-tier quotas).
> 4. **Live npm Registry (`npm view`) & Local Host Inspection** (`OpenJDK 21.0.13.1`, `Node v26.13.0`, `C:` vs `D:` storage).

---

## 1. Project Scope Lock & Spec Engine Routing

| Field | Locked Decision |
| :--- | :--- |
| **Project Name** | **PulseGuard** (Rename-safe via configuration constants) |
| **Workspace Root** | `D:\codes\PulseGuard` |
| **Project Type** | **Greenfield** (Side-project / personal production portfolio platform; not run 24/7 unattended) |
| **Locked Spec Engine** | **GitHub Spec Kit (`Spec Kit`)** (`C:\Users\Agssk\.local\bin\specify.exe`) |
| **Core Product Identity** | **Silent Failure Detection & Keep-Alive Uptime Monitor** — *"The API & website monitor that catches `200 OK` lies and keeps free-tier deployments warm."* Automatically infers value-free JSON response schemas, detects structural drift (`INFO` / `WARNING` / `BREAKING`), runs 10-minute Keep-Alive pings, sends personal incident alerts via Resend Email & Webhooks, and provides grounded Gemini AI drift explanations + Incident Memory RAG. |
| **Target Audience** | 1. **Owner / Personal Dogfooding:** Monitoring the builder's own deployed websites/APIs + third-party API dependencies with low-noise email alerts and 10-minute Keep-Alive pings.<br>2. **Portfolio Reviewers:** Backend / Full-Stack Hiring Managers evaluating Java 21, Spring Boot 4, React 19, System Design, Security (SSRF/AES-GCM/JWT), Observability, and Grounded AI/RAG. |
| **Host Machine & Storage Facts (Observed)** | Windows 11, **15.44 GB RAM**, `OpenJDK 21.0.13.1 LTS`, `Node.js v26.13.0`, `npm 11.20.0`, `wsl.exe` installed.<br>**CRITICAL STORAGE FACT:** `C:` drive has ONLY **`16.31 GB` free** (`127.92 GB` used), whereas `D:` drive has **`203.75 GB` free**. **Mandatory Rule:** Project root (`D:\codes\PulseGuard`), future Docker WSL2 virtual disk (`D:\DockerData`), Maven local repository (`D:\caches\.m2`), and npm caches MUST reside on **`D:` drive** so `C:` never fills up. Zero software downloads occur during the Documentation phase. |

### Locked v1 In-Scope (All User Decisions Confirmed)
1. **Auth & Security Core:** Spring Boot `4.2.0` (Java 21) Modular Monolith + Worker, Maven Wrapper (`./mvnw.cmd`), Flyway PostgreSQL migrations, stateless JWT Access (`15m`) + rotating Refresh Tokens (`7d`, SHA-256 hashed in DB) via Spring Security `7.2.0` OAuth2 Resource Server (`NimbusJwtEncoder` / `NimbusJwtDecoder`), AES-256-GCM encrypted custom monitor headers (`Authorization`, `x-api-key`) at rest, zero secret logging.
2. **Check Engine, Keep-Alive Mode & Anti-Flapping:**
   - Java 21 Virtual Threads (`spring.threads.virtual.enabled=true`) + PostgreSQL `SELECT ... FOR UPDATE SKIP LOCKED` check leasing.
   - **10-Minute Keep-Alive Monitor Preset (`intervalSeconds = 600`):** One-click preset in UI/API designed to periodically ping personal deployed websites/backends (e.g., free-tier web services/functions) every 10 minutes to keep downstream instances warm while verifying uptime & response health.
   - Resolved-IP **SSRF Guard** (rejecting loopback, RFC1918 private, link-local `169.254.169.254`, multicast, IPv6 ULA/mapped IPv4 post-DNS resolution, disabled auto-redirects, `5s` connect / `10s` read timeout, `1 MB` max body read), TLS/SSL certificate expiry countdown, and 4-state Anti-Flapping State Machine (`UP -> DEGRADED -> CONFIRMED_DOWN -> RECOVERED`).
3. **Silent Failure / Schema Drift Engine (Core Differentiator):**
   - Multi-sample (`N = 5` initial `2xx` JSON responses) **value-free structural schema inference** (nested objects, primitive types, empty-array `ARRAY<UNKNOWN>` handling, field presence ratios `0.0–1.0`, dynamic-key map collapsing `> 50` keys).
   - Drift severity classification: `INFO` (new optional field added or previously optional field omitted), `WARNING` (nullable flip or non-breaking widening), `BREAKING` (required field removed, incompatible primitive/container type change, or `200 OK` returning non-JSON HTML/error page when JSON baseline expected).
   - 1-click **"Accept New Baseline"** workflow + strict **value-free PII stripping** (never persist raw response field values).
4. **Event Fan-out, Caching & Personal Resend Email Alerting:**
   - **Aiven Free Kafka** (`SASL_SSL` / `SCRAM-SHA-256`, locked to **3 topics**: `pulseguard.check.results`, `pulseguard.state.alerts`, `pulseguard.drift.events`).
   - **Upstash Redis Free** (`rediss://` TLS via Lettuce; writes strictly limited to state changes, alert cooldown locks `SET NX EX`, API rate limiting, and `15s` dashboard summary cache).
   - **Alert Channels:** **Resend Email API (`com.resend:resend-java:4.33.0`)** for personal downtime & `BREAKING` schema drift emails (`onboarding@resend.dev` to owner email, or verified domain) + **Generic/Discord Webhook** channel, protected by Resilience4j Circuit Breaker (`resilience4j-spring-boot4:2.4.0`) + 15-minute default alert cooldown.
   - Check rollup & 48-hour raw check cleanup job.
5. **Grounded AI Drift Explainer & Incident Memory RAG:**
   - **Google Gemini Java SDK (`com.google.genai:google-genai:2.6.0`)** (downloaded automatically by Maven during future build/setup phase, only when AI module is enabled/configured via `GOOGLE_API_KEY`).
   - **AI Drift Explainer (`gemini-4-hydrogen` default, configurable to `gemini-3.5-flash-lite`):** Strictly fed deterministic before/after structural schema diff + status transition timeline; outputs structured JSON (`summary`, `probableImpact`, `recommendedChecks`, `evidenceCitations`). Gracefully degrades if `GOOGLE_API_KEY` is unset.
   - **Incident Memory RAG (`gemini-embedding-001` at `768` dims + Neon `pgvector` via `hibernate-vector`):** Embeds resolved incidents + user resolution notes; retrieves top-3 similar past incidents (`WHERE user_id = ? ORDER BY embedding <=> ? LIMIT 3`).
   - **LLM Observability:** Records `model`, `prompt_tokens`, `completion_tokens`, `latency_ms`, `cache_hit`, and `estimated_cost_usd` per AI invocation.
6. **Observability, React Dashboard & Chaos Demo Simulator:**
   - **Observability:** Spring Boot 4 `spring-boot-starter-opentelemetry` exporting bounded-cardinality OTLP metrics & traces to **Grafana Cloud Free Tier** (and compatible with optional local `grafana/otel-lgtm` container once Docker is installed on `D:\DockerData`).
   - **React Dashboard:** React `19.3.1` + Vite `8.4.2` + Tailwind CSS `4.3.5` (`@tailwindcss/vite`) + React Router `8.5.4` (`"react-router"`) + TanStack Query `5.108.7` + Zustand `5.1.0` + Zod `4.6.7`. Includes global **Scheduler Pause/Resume Toggle** for side-project idle savings.
   - **Chaos Target Simulator (`/api/v1/chaos/*`):** Built-in controllable mock endpoint with dashboard toggles (*Healthy JSON*, *Inject HTTP 500*, *Inject 3s Latency*, *Drop Required JSON Field / Type Flip*).

### Explicitly Out-of-Scope for v1
- **Deferred to v1.5:** Custom MCP Server; Public Status Page (`/status/:slug`) & Embeddable SVG Badge.
- **Deferred to v2 / Cut:** Webhook Inspector & Time-Travel Replay, Elasticsearch & ELK Stack, User-uploaded PDF/S3 Runbooks, Microservices (Eureka / Config Server / Gateway), Kubernetes, Multi-region edge agents.

---

## 2. Verified Tech Stack Table

### A. Backend (`backend/` — Java 21 + Spring Boot 4.2.0)

| Tool / Library | Exact Verified Version | Official Docs Verified (Context7 / Docs MCP) | Web Evidence URL (Tavily / Registry) | Exact Usage Notes & Breaking Caveats |
| :--- | :--- | :--- | :--- | :--- |
| **JDK** | `OpenJDK 21.0.13.1 LTS` | Host verified (`java -version`) | Local host (`C:\Program Files\Eclipse Adoptium\...`) | Set `spring.threads.virtual.enabled=true`. Never wrap blocking I/O in `synchronized` (use `ReentrantLock`). |
| **Spring Boot Parent** | `4.2.0` | [Context7: spring-boot](https://context7.com/spring-projects/spring-boot) | [Spring Blog 4.2.0](https://spring.io/blog/2026/11/19/spring-boot-4-2-0-available-now) · [Maven Central](https://mvnrepository.com/artifact/org.springframework.boot/spring-boot-starter-parent/versions) | Plain explanation: Spring Boot 3.5 reached EOL June 30, 2026. Boot `4.2.0` (GA Nov 19, 2026) is the current active LTS-track release (free OSS support through Dec 31, 2027), managing Spring Framework `7.1.0`, Spring Security `7.2.0`, Hibernate `7.4.15.Final`, Jackson `3.1.8`, Micrometer `1.18.0`, Tomcat `11.0.27`. |
| **Web & REST Client** | `spring-boot-starter-webmvc`, `spring-boot-starter-restclient`, `spring-boot-starter-validation` (Boot `4.2.0` BOM) | [Context7: spring-boot](https://context7.com/spring-projects/spring-boot) | [Boot 4 Cheat Sheet](https://archon-eight.vercel.app/cheat-sheets/spring-boot) | Boot 4 renamed `web` -> `webmvc` and separated `restclient`. `RestTemplate` is deprecated in `4.2.0`; use `RestClient` for standard calls and `java.net.http.HttpClient` for SSRF-guarded monitor probes. |
| **Jackson 3 JSON** | `3.1.8` (Boot `4.2.0` BOM) | [Context7: spring-boot](https://context7.com/spring-projects/spring-boot) | [Boot 3 to 4 Migration](https://ankurm.com/spring-boot-3-to-4-migration-guide) | Core classes live in `tools.jackson.databind.*` (`JsonMapper`, `JsonNode`); annotations remain in `com.fasterxml.jackson.annotation.*`. |
| **JPA + `pgvector`** | `spring-boot-starter-data-jpa`, `org.postgresql:postgresql`, `org.hibernate.orm:hibernate-vector` (`7.4.15.Final` Boot BOM) | [Context7: hibernate-orm](https://context7.com/hibernate/hibernate-orm) · [Context7: pgvector](https://context7.com/websites/deepwiki_pgvector_pgvector) | [Hibernate Vector + Boot 4.2](https://ankurm.com/hibernate-vector-pgvector-similarity-search-hql-spring-data-jpa) | Map embeddings with `@JdbcTypeCode(SqlTypes.VECTOR)` + `@Array(length = 768)` on `float[]`. HNSW index uses `vector_cosine_ops` (`<=>`). |
| **Flyway** | `spring-boot-starter-flyway` + `org.flywaydb:flyway-database-postgresql` (Boot `4.2.0` BOM) | [Context7: spring-boot](https://context7.com/spring-projects/spring-boot) | [Boot 4 Migration Guide](https://dev-post.com/spring-boot-4-migration-guide) | **Mandatory:** `flyway-core` alone silently skips migrations in Boot 4; `spring-boot-starter-flyway` is required. |
| **Security & JWT** | `spring-boot-starter-security` + `spring-boot-starter-security-oauth2-resource-server` (Boot `4.2.0` BOM) | [Context7: spring-security](https://context7.com/spring-projects/spring-security-samples) | [Spring Security JWT Boot 4](https://www.techtriber.com/blog/spring-security-jwt-spring-boot) | Uses `NimbusJwtEncoder` / `NimbusJwtDecoder`. Zero external `jjwt` dependency needed. |
| **Kafka** | `spring-boot-starter-kafka` (Boot `4.2.0` BOM) | [Context7: spring-boot](https://context7.com/spring-projects/spring-boot) | [Aiven Kafka SASL Auth](https://aiven.io/docs/products/kafka/howto/kafka-sasl-auth) | `SASL_SSL` + `SCRAM-SHA-256` + Aiven project `ca.pem` truststore. |
| **Redis** | `spring-boot-starter-data-redis` (Lettuce, Boot `4.2.0` BOM) | [Context7: spring-boot](https://context7.com/spring-projects/spring-boot) | [Upstash TLS Fixes](https://www.tryorbye.com/products/upstash/issues/econnreset) | Must use `rediss://` TLS URL with Lettuce (never Jedis). |
| **Resilience & Circuit Breaker** | Spring 7 `@EnableResilientMethods` (`@Retryable`, `@ConcurrencyLimit`) + `io.github.resilience4j:resilience4j-spring-boot4:2.4.0` + `spring-boot-starter-aspectj` | [Context7: resilience4j](https://context7.com/resilience4j/resilience4j) (`llms.txt` verified) | [Boot 4 Native Retry](https://www.danvega.dev/blog/spring-boot-4-native-retry-support) · [Resilience4j #2371](https://github.com/resilience4j/resilience4j/issues/2371) | Use `resilience4j-spring-boot4:2.4.0` for CircuitBreaker around Resend/Webhook notifications; use Spring 7 built-in `@Retryable` (`org.springframework.resilience.annotation.Retryable`) for transient retries. |
| **Resend Email SDK** | `com.resend:resend-java:4.33.0` | [Context7: resend-java](https://context7.com/resend/resend-java) (`llms.txt` verified: `Resend.builder().apiKey(...).connectTimeout(...).readTimeout(...).build()`) | [Maven Central 4.33.0](https://mvnrepository.com/artifact/com.resend/resend-java) · [Resend Pricing 2026](https://nuntly.com/resend-pricing) | Personal side-project alerting (`3,000/mo`, `100/day` free cap). Supports `onboarding@resend.dev` to owner email without custom domain. |
| **Google Gemini Java SDK** | `com.google.genai:google-genai:2.6.0` | Official Gemini Docs MCP (`java-sdk/README.md`) & [Context7: java-genai](https://context7.com/websites/deepwiki_googleapis_java-genai) | Official Gemini Docs MCP | Optional/lazy bean activated when `GOOGLE_API_KEY` is present; models: `gemini-4-hydrogen` (or `gemini-3.5-flash-lite`) + `gemini-embedding-001` (`768` dims). |
| **Observability** | `spring-boot-starter-opentelemetry` + `spring-boot-starter-actuator` (Boot `4.2.0` BOM) | [Context7: spring-boot](https://context7.com/spring-projects/spring-boot) | [Boot 4 OpenTelemetry](https://danvega.dev/blog/opentelemetry-spring-boot) | Exports OTLP metrics & traces to Grafana Cloud Free Tier (or local `grafana/otel-lgtm` container). |
| **Testing** | `spring-boot-starter-webmvc-test`, `spring-boot-starter-data-jpa-test`, `spring-security-test`, H2 (unit/slice test scope) | [Context7: spring-boot](https://context7.com/spring-projects/spring-boot) | [Boot 4 Migration Guide](https://ankurm.com/spring-boot-3-to-4-migration-guide) | Use `@MockitoBean` (never removed `@MockBean`) and `@AutoConfigureMockMvc` / `RestTestClient`. Zero Docker required for `./mvnw.cmd test`. |

### B. Frontend (`frontend/` — React 19 + Vite 8 + TypeScript 7)

| Tool / Library | Exact Verified Version | Official Docs Verified (Context7) | Web Evidence URL (Tavily / npm) | Exact Usage Notes & Breaking Caveats |
| :--- | :--- | :--- | :--- | :--- |
| **React** | `react@19.3.1`, `react-dom@19.3.1` | Live `npm view` verified | Live npmjs.org (2026-12-12) | Functional components + custom hooks (`<= 200 LOC` per file). |
| **Vite** | `vite@8.4.2` | Live `npm view` verified | [Tailwind + Vite 8](https://benjamincrozat.com/tailwind-css-vite-8-support) | Dev server port `5173`, proxy `/api` to `http://localhost:8080` in dev. |
| **Tailwind CSS** | `tailwindcss@4.3.5`, `@tailwindcss/vite@4.3.5` | [Context7: tailwindcss](https://context7.com/tailwindlabs/tailwindcss) | [Tailwind v4 Vite Guide](https://www.oflight.co.jp/en/columns/tanstack-router-tailwind-vite-2026-07) | Config-less setup: `tailwindcss()` in `vite.config.ts` and `@import "tailwindcss";` in `src/index.css`. |
| **React Router** | `react-router@8.5.4` | [Context7: react-router](https://context7.com/remix-run/react-router) (`llms.txt`: `npm install react-router@latest`) | [React Router v8 Guide](https://blog.codercops.com/blog/react-router-v8-migration-guide-2026) | Plain explanation: Old package `react-router-dom` was retired; install and import everything (`createBrowserRouter`, `RouterProvider`, `Navigate`, `Outlet`, `Link`) directly from `"react-router"`. |
| **TanStack Query** | `@tanstack/react-query@5.108.7` | [Context7: tanstack/query](https://context7.com/tanstack/query) (`llms.txt` verified) | Live npmjs.org (2026-12-12) | All server state (`useQuery`, `useMutation`, `QueryClientProvider`, `15s` dashboard polling when active). |
| **Zustand** | `zustand@5.1.0` | [Context7: pmndrs/zustand](https://context7.com/pmndrs/zustand) (`llms.txt` verified: `create<State>()(persist(...))`) | Live npmjs.org (2026-12-12) | Client-only state (auth user metadata, in-memory access token, UI filters, theme). Use curried `create<T>()(...)` TypeScript syntax. |
| **TypeScript, Zod & Icons** | `typescript@7.0.2`, `zod@4.6.7`, `lucide-react@1.90.0` | Live `npm view` verified | Live npmjs.org (2026-12-12) | Strict TS types + Zod form/schema validation + Lucide icons. |

---

## 3. Architecture Decision Log (ADR)

| ADR ID | Decision | Chosen Option | Rejected Alternatives | Concrete Trade-Offs |
| :--- | :--- | :--- | :--- | :--- |
| **ADR-01** | **Backend Architecture** | **Spring Boot `4.2.0` Modular Monolith** (feature packages + toggleable scheduler) | Microservices (Eureka/Gateway) or EOL Spring Boot 3.5 | Boot 3.5 is EOL. Modular monolith avoids distributed operational overhead for a personal/portfolio app while enforcing strict module boundaries. |
| **ADR-02** | **Storage-Safe Hybrid Cloud + Optional `D:` Docker** | **Cloud Free-Tier Data Plane** (Neon + Upstash + Aiven + Grafana Cloud + Resend) + future Docker strictly redirected to `D:\DockerData` | Default `C:`-drive Docker Compose stack | Host `C:` drive has only **`16.31 GB` free** (`D:` has `203.75 GB`). Keeping stateful DB/Kafka/Redis in cloud free tiers prevents gigabytes of local container volumes, and redirecting Docker/Maven caches to `D:` protects Windows stability. |
| **ADR-03** | **JWT Implementation** | **Spring Security `7.2.0` `NimbusJwtEncoder` / `NimbusJwtDecoder`** + DB-hashed Refresh Tokens | `jjwt` `0.13.0` | Native Boot 4 starter (`spring-boot-starter-security-oauth2-resource-server`) has zero Jackson 2 conflict with Boot 4's Jackson 3. |
| **ADR-04** | **Silent Failure Engine** | **Multi-Sample Value-Free Structural Schema AST** (`JSONB` in Postgres) | Raw payload diffing / Manual OpenAPI assertions | Zero PII leakage, tiny storage footprint (<5 KB per schema), and zero-config drift detection (`INFO` / `WARNING` / `BREAKING`), while still supporting explicit optional status/latency thresholds and **10-Minute Keep-Alive** mode. |
| **ADR-05** | **Personal Alerting** | **Resend Java SDK (`4.33.0`) + Webhook Channel** behind Resilience4j Circuit Breaker & Redis 15m Cooldown | Raw SMTP / Unthrottled per-check emails | Ideal for low-frequency personal side-project alerts (`3,000/mo`, `100/day` free); Redis cooldown guarantees one outage never burns the daily email quota. |
| **ADR-06** | **Grounded AI & RAG** | **Optional/Graceful Gemini SDK (`2.6.0`)** (`gemini-4-hydrogen` + `gemini-embedding-001` `768d` in Neon `pgvector`) | Mandatory ungrounded LLM on every ping | Core monitoring works 100% deterministically even without an AI key; when enabled, AI only runs on state/drift incidents with exact structural diffs + past incident RAG + token/cost logging. |

---

## 4. Verified API & Configuration Signatures (Zero-Guess Reference for Stage 2)

1. **Resend Java SDK (`com.resend:resend-java:4.33.0` — Context7 `llms.txt` Verified):**
   - Client builder with timeouts:
     ```java
     Resend resend = Resend.builder()
         .apiKey(apiKey)
         .connectTimeout(Duration.ofSeconds(5))
         .readTimeout(Duration.ofSeconds(15))
         .build();
     ```
   - Send transactional email via `resend.emails().send(CreateEmailOptions.builder().from(...).to(...).subject(...).html(...).build())`.
2. **Zustand `5.1.0` TypeScript Store (Context7 `llms.txt` Verified):**
   - Must use curried `create<AuthState>()(...)` for TypeScript middleware inference (`persist` from `'zustand/middleware'`).
3. **React Router `8.5.4` (Context7 `llms.txt` Verified):**
   - Install `react-router` (NOT `react-router-dom`). Use `createBrowserRouter([...])` and `<RouterProvider router={router} />` imported from `"react-router"`.
4. **Google Gen AI Java SDK (`com.google.genai:google-genai:2.6.0` — Official Gemini Docs MCP Verified):**
   - Client: `Client client = Client.builder().apiKey(apiKey).build();`
   - Embeddings: `client.models.embedContent("gemini-embedding-001", text, EmbedContentConfig.builder().outputDimensionality(768).build());`
   - Text / Structured JSON: `client.models.generateContent("gemini-4-hydrogen", prompt, GenerateContentConfig.builder().responseMimeType("application/json").responseSchema(...).build());`
5. **Spring Boot `4.2.0` Key Properties (`application.yaml`):**
   - `spring.threads.virtual.enabled: true`
   - `management.otlp.metrics.export.url` & `management.opentelemetry.tracing.export.otlp.endpoint`
   - Jackson 3 package root: `tools.jackson.databind.json.JsonMapper` and `tools.jackson.databind.JsonNode`.
   - Hibernate Vector column: `@JdbcTypeCode(SqlTypes.VECTOR) @Array(length = 768) private float[] embedding;`.

---

## 5. Pre-Mortem Risk & Mitigation Register

| Risk ID | Failure Mode | Mandatory Design Rule |
| :--- | :--- | :--- |
| **PM-01** | **`C:` Drive Disk Full (`16.31 GB` free)** during future Docker / Maven / npm setup | Document explicit `D:` drive paths in setup/quickstart docs: project at `D:\codes\PulseGuard`, Maven local repo `D:\caches\.m2\repository`, npm cache `D:\caches\npm-cache`, Docker WSL disk at `D:\DockerData`. Keep DB/Redis/Kafka on cloud free tiers. |
| **PM-02** | **Spring Boot 4 / React Router 8 Legacy Syntax Hallucination** | Forbid `com.fasterxml.jackson.databind.*`, `spring-boot-starter-web`, bare `flyway-core`, `@MockBean`, `resilience4j-spring-boot3`, `jjwt`, and `react-router-dom` across all specs and tasks. |
| **PM-03** | **SSRF / DNS Rebinding via Monitor URL** | Validate every DNS-resolved IP against private/loopback/link-local (`169.254.169.254`) blocklists at connection time, disable HTTP redirects by default, cap response read at `1 MB`, and enforce `5s`/`10s` timeouts. |
| **PM-04** | **False-Positive Schema Drift Alerts** | Require `N = 5` `2xx` JSON baseline samples, treat empty arrays `[]` as `ARRAY<UNKNOWN>` (non-breaking), track field presence ratio (`< 1.0` = optional), collapse `> 50` dynamic keys into `MAP`, and expose 1-click "Accept New Baseline". |
| **PM-05** | **Cloud Free-Tier Quota Burn When Idle** | Side-project mode: provide UI + API `schedulerEnabled` pause/resume toggle, 10-min Keep-Alive preset (`600s`), Redis write-only-on-state-change/dedup/15s-cache, max 3 Aiven Kafka topics, 15m Resend email cooldown, and bounded OTLP metric tags. |
| **PM-06** | **Cloud TLS / Idle Connection Resets (Neon, Upstash, Aiven)** | Require `rediss://` TLS on Lettuce, `SASL_SSL` (`SCRAM-SHA-256` + `ca.pem`) on Kafka, and HikariCP `maxLifetime: 240000` (4m, no idle keepalive ping so Neon scales to zero cleanly when paused). |

---

## 6. Coding-Quality Guardrails for Stage 2 (`constitution.md` & `tasks.md`)

1. **Low-LOC Modularity:** Target `<= 200 LOC` per file (hard ceiling `250 LOC`). Split by domain feature (`auth`, `monitor`, `checker`, `drift`, `incident`, `alert`, `ai`, `chaos`, `common`).
2. **Reusable Shared Catalog First:** Build shared primitives (`ApiResponse`, `ProblemDetail` handler, `AesGcmCryptoService`, `SsrfGuard`, frontend `apiClient`, `StatusBadge`, `SeverityBadge`, `JsonSchemaDiffView`, `queryKeys`) in Foundational Phase before feature stories.
3. **Swarm/Boost Non-Overlapping File Ownership:** Within any parallel `[P]` batch in `tasks.md`, two tasks MUST NEVER touch the same file (`pom.xml`, `application.yaml`, Flyway migration version numbers, `router.tsx`, etc. are strictly sequential).
4. **Deterministic Local Verification:** `./mvnw.cmd test` (unit/slice tests using H2/Mockito without Docker or live cloud keys) and `npm run build` MUST pass after every story phase.
