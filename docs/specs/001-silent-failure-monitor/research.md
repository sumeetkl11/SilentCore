# Phase 0 Research Consolidation: PulseGuard (`001-silent-failure-monitor`)

> **Canonical Source of Truth:** All live web evidence URLs, Context7 `llms.txt` verifications, exact versions, and free-tier ceiling calculations live in [`docs/01-research-verification.md`](../../docs/01-research-verification.md). Every unknown from Technical Context is resolved below.

## Decision 1: Backend Runtime & Framework Generation
- **Decision**: Java `21` (`OpenJDK 21.0.13.1 LTS`) + **Spring Boot `4.2.0`** modular monolith (`spring-boot-starter-webmvc`, `spring-boot-starter-restclient`, `spring-boot-starter-data-jpa`, `spring-boot-starter-flyway` + `flyway-database-postgresql`, `spring-boot-starter-security-oauth2-resource-server`, `spring-boot-starter-kafka`, `spring-boot-starter-data-redis`, `spring-boot-starter-opentelemetry`, `spring-boot-starter-aspectj`).
- **Rationale**: Spring Boot `3.5` reached OSS EOL on June 30, 2026 and `4.0` reaches OSS EOL on December 31, 2026. Spring Boot `4.2.0` (GA November 19, 2026) provides free OSS support through December 31, 2027, first-class Java 21 Virtual Threads, native `@EnableResilientMethods` (`@Retryable` / `@ConcurrencyLimit`), Jackson `3.1.8` (`tools.jackson.databind.*`), Hibernate `7.4.15.Final` (`hibernate-vector`), and unified OTLP telemetry export.
- **Alternatives considered**: Spring Boot `3.5.16` (rejected: OSS EOL); Microservices with Eureka/Gateway (rejected: unnecessary RAM/ops overhead for a personal/portfolio deployment).

## Decision 2: Stateless Authentication Without Jackson 2 Classpath Clash
- **Decision**: Spring Security `7.2.0` OAuth2 Resource Server (`NimbusJwtEncoder` / `NimbusJwtDecoder` with HMAC-SHA256 or RSA-256) for 15-minute access tokens + SHA-256 hashed rotating refresh tokens in PostgreSQL.
- **Rationale**: Popular third-party `jjwt-jackson` (`0.13.0`) transitively depends on Jackson 2 (`com.fasterxml.jackson.databind`), conflicting with Spring Boot 4's Jackson 3 (`tools.jackson.databind`). Nimbus JOSE+JWT ships inside Boot 4's managed starter with zero conflict.
- **Alternatives considered**: `io.jsonwebtoken:jjwt:0.13.0` (rejected: Jackson 2 bridge required); stateful HTTP sessions (rejected: complicates stateless SPA + future `v1.5` MCP/API token auth).

## Decision 3: Storage-Safe Hybrid Cloud Free-Tier Data Plane + `D:` Drive Local Redirection
- **Decision**: **Neon Free** (`PostgreSQL + pgvector`, `1 GB`, `100 CU-hrs/mo`), **Upstash Redis Free** (`256 MB`, `500K commands/mo`, TLS `rediss://`), **Aiven Free Kafka** (`3` topics within `5-topic` limit, `SASL_SSL` / `SCRAM-SHA-256`), **Grafana Cloud Free** (`10k` active OTLP metric series, `50 GB` traces/logs), and **Resend Free** (`com.resend:resend-java:4.33.0`, `3,000/mo`, `100/day`). All local project files (`D:\codes\PulseGuard`), Maven caches (`D:\caches\.m2`), npm caches (`D:\caches\npm-cache`), and future Docker WSL2 disks (`D:\DockerData`) reside on `D:`.
- **Rationale**: Host `C:` drive has only `16.31 GB` free while `D:` has `203.75 GB` free, and the project runs as a personal side-project (with an explicit global Scheduler Pause toggle) rather than a 24/7 unpaused cluster.
- **Alternatives considered**: Default `C:`-drive full Docker stack (rejected: exhausts `C:` disk space and 15.44 GB host RAM); Upstash Kafka (rejected: discontinued March 2025).

## Decision 4: Value-Free Structural Schema Inference & 10-Minute Keep-Alive
- **Decision**: Build a deterministic Jackson 3 `JsonNode` structural walker (`SchemaInferer` + `SchemaDriftClassifier`) that learns a baseline over `N = 5` consecutive `2xx` JSON responses, strips all literal values, tracks per-path presence ratios (`0.0–1.0`), treats empty arrays as `ARRAY<UNKNOWN>`, collapses `> 50` dynamic keys into `MAP`, and supports a 1-click **10-Minute Keep-Alive (`600s`)** monitor preset.
- **Rationale**: Directly solves silent `200 OK` third-party/personal API breakage with zero PII storage risk and zero false-positive noise on optional fields/empty arrays, while covering the owner's personal free-tier deployment keep-alive use case.
- **Alternatives considered**: Storing raw response bodies for diffing (rejected: leaks PII/tokens and bloats Neon's `1 GB` quota); requiring user-authored OpenAPI specs (rejected: loses zero-config advantage).

## Decision 5: Optional Grounded Gemini AI + Hibernate 7 `pgvector` Incident Memory
- **Decision**: Official Google Gen AI Java SDK (`com.google.genai:google-genai:2.6.0`) invoking `gemini-4-hydrogen` (or `gemini-3.5-flash-lite`) with JSON schema output grounded strictly on structural diffs + status timelines, paired with `gemini-embedding-001` (`768` dimensions) persisted via Hibernate `7.4` `hibernate-vector` (`@JdbcTypeCode(SqlTypes.VECTOR)`) in Neon PostgreSQL, wrapped in an `@ConditionalOnProperty` / graceful fallback adapter.
- **Rationale**: Verified directly in official Gemini Java SDK docs (`2.6.0`); `768` dimensions minimize Neon vector index size while keeping tenant filtering (`WHERE user_id = ?`) atomic in SQL.
- **Alternatives considered**: Separate Qdrant/Pinecone cloud service (rejected: extra external dependency and cross-system tenant sync); ungrounded runbook PDF uploads (rejected: high hallucination risk and unnecessary S3 storage).

## Decision 6: Frontend SPA Stack
- **Decision**: React `19.3.1` + Vite `8.4.2` + TypeScript `7.0.2` + Tailwind CSS `4.3.5` (`@tailwindcss/vite`, config-less CSS) + React Router `8.5.4` (importing directly from `"react-router"`) + TanStack Query `5.108.7` + Zustand `5.1.0` + Zod `4.6.7` + Lucide React `1.90.0`.
- **Rationale**: Every version verified live against `npmjs.org` on 2026-12-12 and compatible with the host's installed `Node.js v26.13.0` while directly teaching all 5 missing React ecosystem skills from the owner's Gap Report.
- **Alternatives considered**: Next.js SSR (rejected: Spring Boot already serves as the authoritative API backend); legacy `react-router-dom` / Tailwind v3 `tailwind.config.js` (rejected: retired/superseded in 2026).
