<!--
Sync Impact Report
- Version change: N/A (template) -> 1.0.0
- Modified principles:
  - [PRINCIPLE_1_NAME] -> I. Low-LOC Modularity & Feature Boundaries
  - [PRINCIPLE_2_NAME] -> II. Reusable Shared Primitives First
  - [PRINCIPLE_3_NAME] -> III. Verified Stack & Zero Legacy Hallucination (NON-NEGOTIABLE)
  - [PRINCIPLE_4_NAME] -> IV. SSRF Defense, Encryption & Value-Free Inspection (NON-NEGOTIABLE)
  - [PRINCIPLE_5_NAME] -> V. Cloud Free-Tier Quota & D-Drive Storage Hygiene
- Added sections:
  - Principle VI. Deterministic Verification & Swarm File Isolation
  - Verified Stack & Storage Constraints
  - Development Workflow & Quality Gates
- Removed sections: None
- Templates requiring updates: None (aligned with resolved Spec Kit v1.5.1 templates)
- Follow-up TODOs: None
-->

# PulseGuard Constitution

## Core Principles

### I. Low-LOC Modularity & Feature Boundaries
Every source file MUST have a single clear responsibility and target `<= 200` lines of code, with a hard split ceiling at `250` lines of code. Backend Java packages MUST be organized by domain capability (`common`, `auth`, `monitor`, `checker`, `drift`, `incident`, `alert`, `ai`, `chaos`) rather than giant cross-domain utility classes, and frontend code MUST isolate route views, domain hooks, and shared UI primitives. Rationale: Small, self-contained modules prevent LLM context drift and enable conflict-free parallel `/swarm` implementation.

### II. Reusable Shared Primitives First
Engineers and coding agents MUST check and reuse the canonical shared catalog (`docs/02-architecture-and-contracts.md`) before creating new wrappers, HTTP clients, badges, diff viewers, or exception handlers. Shared error handling MUST emit standardized RFC 7807 `ProblemDetail` payloads on the backend and use a single typed `apiClient` + `queryKeys` factory on the frontend. Rationale: Eliminates duplicate state/fetch logic and keeps behavior uniform across user stories.

### III. Verified Stack & Zero Legacy Hallucination (NON-NEGOTIABLE)
All dependencies, package imports, and configuration keys MUST strictly match `docs/01-research-verification.md`. Code MUST target **Spring Boot `4.2.0`** on **Java `21`** (`spring-boot-starter-webmvc`, `spring-boot-starter-flyway` + `flyway-database-postgresql`, `spring-boot-starter-restclient`, `spring-boot-starter-security-oauth2-resource-server`, `spring-boot-starter-opentelemetry`, Jackson 3 `tools.jackson.databind.*`, `io.github.resilience4j:resilience4j-spring-boot4:2.4.0`, `com.resend:resend-java:4.33.0`, `com.google.genai:google-genai:2.6.0`, and `@MockitoBean`) and **React `19.3.1` + Vite `8.4.2` + Tailwind CSS `4.3.5` (`@tailwindcss/vite`) + React Router `8.5.4` (`"react-router"`) + TanStack Query `5.108.7` + Zustand `5.1.0`**. Legacy Boot 3 imports (`com.fasterxml.jackson.databind.*`, `@MockBean`, `spring-boot-starter-web`, `resilience4j-spring-boot3`, `jjwt`) and retired `react-router-dom` imports are strictly forbidden.

### IV. SSRF Defense, Encryption & Value-Free Inspection (NON-NEGOTIABLE)
Every outbound monitor probe MUST pass through a DNS-resolving SSRF guard that rejects loopback, RFC1918 private, link-local (`169.254.169.254`), multicast, and IPv6 ULA/mapped-IPv4 addresses at connection time, disables automatic HTTP redirects, caps response reads at `1 MB`, and enforces `5s` connect / `10s` read timeouts. Custom monitor headers (`Authorization`, `x-api-key`) MUST be encrypted at rest using AES-256-GCM and NEVER written to logs or API responses. Schema drift inspection MUST extract only value-free structural types and field paths in memory and discard raw payload values immediately.

### V. Cloud Free-Tier Quota & D-Drive Storage Hygiene
Because the host `C:` drive has limited free space (`16.31 GB`) while `D:` has `203.75 GB`, all project workspaces (`D:\codes\PulseGuard`), local build caches (`D:\caches\.m2`, `D:\caches\npm-cache`), and future Docker WSL2 virtual disks (`D:\DockerData`) MUST reside on `D:`. Runtime code MUST respect personal side-project cloud free-tier ceilings: pauseable scheduler toggle (preserving Neon `100 CU-hours/mo`), Redis writes restricted to state transitions, alert cooldown locks, rate limiting, and `15s` summary caching (preserving Upstash `500K commands/mo`), maximum `3` Kafka topics on Aiven Free, `15-minute` alert cooldown on Resend (`100 emails/day` cap), and bounded-cardinality OTLP metric tags (never tagging `url` or `monitor_id` on Grafana Cloud's `10k` series tier).

### VI. Deterministic Verification & Swarm File Isolation
Parallel tasks within the same execution batch MUST own strictly disjoint file paths; shared files (`pom.xml`, `application.yaml`, Flyway migration numbers, `package.json`, `router.tsx`) MUST only be edited in sequential tasks. Core domain logic (SSRF guard, AES-GCM crypto, schema inference, drift severity classifier, anti-flapping state machine) MUST pass deterministic JUnit 5 unit tests via `./mvnw.cmd test` without requiring local Docker or live cloud credentials, and frontend changes MUST pass `npm run typecheck` and `npm run build` without regressing prior user stories.

## Verified Stack & Storage Constraints

- **Single Source of Truth**: `docs/01-research-verification.md` governs all library versions, cloud limits, and SDK signatures. Any unverified addition MUST be blocked or verified before implementation.
- **No Premature Infra Bloat**: Webhook Time-Travel Replay, Elasticsearch/ELK, S3 PDF Runbooks, Eureka/Config Server, and Kubernetes are out of scope for `v1`; Custom MCP Server and Public SVG Badge belong to `v1.5`.
- **Graceful Optional AI**: Core uptime, 10-minute Keep-Alive pinging, schema drift detection, and Resend/Webhook alerting MUST function deterministically even when `GOOGLE_API_KEY` is absent or rate-limited.

## Development Workflow & Quality Gates

1. **Documentation -> Setup -> Verification -> Coding**: No application code or dependency downloads occur during the documentation stage. Environment setup and storage redirection on `D:` are verified before coding begins.
2. **Story-by-Story Delivery**: Implementation proceeds sequentially through Setup and Foundational phases, followed by prioritized user stories (`US1` -> `US5`), verifying each increment independently before advancing.
3. **Zero Secret Commits**: Secrets (`GOOGLE_API_KEY`, Neon/Upstash/Aiven/Resend credentials, JWT keys, AES master key) MUST load exclusively from environment variables documented in `.env.example`.

## Governance

This Constitution supersedes ad-hoc coding shortcuts and unverified tutorial patterns. Any amendment to locked versions, security invariants, or `v1` scope boundaries requires updating `docs/01-research-verification.md` and bumping this Constitution's semantic version (`MAJOR` for principle removals/redefinitions, `MINOR` for new principles/sections, `PATCH` for clarifications) with user sign-off. All `/speckit-analyze` audits and implementation reviews MUST treat Constitution violations as `CRITICAL`.

**Version**: 1.0.0 | **Ratified**: 2026-12-12 | **Last Amended**: 2026-12-12
