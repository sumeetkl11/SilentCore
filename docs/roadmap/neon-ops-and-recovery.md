# Neon PostgreSQL Operations, `-pooler` Split & Recovery Runbook

> **Scope:** Task B4 (`Problem 4` + `[P0].9` from `docs/roadmap/01-v2-master-plan.md`).
> Covers Neon `-pooler` vs direct Flyway separation, Actuator liveness/readiness probes, cold-start resilience, and branch-based point-in-time recovery (PITR) drills.

---

## 1. Neon `-pooler` vs Direct Connection Split (Flyway Safety)

### Why This Split Is Mandatory
Neon's pooled connection string (`-pooler` hostname) routes traffic through **PgBouncer in transaction pooling mode**.
- **Runtime JPA / HikariCP queries (`NEON_JDBC_URL`):** Work cleanly over `-pooler` and multiplex bursts of short transactions across Neon compute connections.
- **Flyway schema migrations (`NEON_DIRECT_JDBC_URL`):** Flyway acquires PostgreSQL **session-level advisory locks** (`pg_try_advisory_lock`) on `flyway_schema_history`. Transaction pooling breaks session locks and causes migration lock errors or hangs.

### Spring Boot Configuration (`backend/src/main/resources/application.yaml`)
```yaml
spring:
  datasource:
    url: ${NEON_JDBC_URL:jdbc:postgresql://localhost:5432/pulseguard}
    username: ${NEON_USERNAME:pulseguard}
    password: ${NEON_PASSWORD:pulseguard}
  flyway:
    enabled: true
    locations: classpath:db/migration
    url: ${NEON_DIRECT_JDBC_URL:${spring.datasource.url}}
    user: ${NEON_USERNAME:pulseguard}
    password: ${NEON_PASSWORD:pulseguard}
    connect-retries: 6
    connect-retries-interval: 20s
```
> **Cold-start retry note:** When `spring.flyway.url` is set, Spring Boot creates a separate `SimpleDriverDataSource` for Flyway (bypassing HikariCP's `initialization-fail-timeout`). `connect-retries: 6` with `connect-retries-interval: 20s` (exponential backoff `1s -> 2s -> 4s -> 8s -> 16s -> 20s` across 7 attempts) preserves resilience across Neon Free wake-ups.

### Owner Production Setup Checklist (Neon Console -> `.env`)
1. Open **Neon Console -> Project -> Connect**.
2. Toggle **Connection pooling: ON** -> copy hostname containing `-pooler` into `NEON_JDBC_URL`:
   ```dotenv
   NEON_JDBC_URL=jdbc:postgresql://ep-<id>-pooler.<region>.aws.neon.tech/neondb?sslmode=require
   ```
3. Toggle **Connection pooling: OFF** -> copy the **direct** hostname (no `-pooler`) into `NEON_DIRECT_JDBC_URL`:
   ```dotenv
   NEON_DIRECT_JDBC_URL=jdbc:postgresql://ep-<id>.<region>.aws.neon.tech/neondb?sslmode=require
   ```
4. Set `NEON_USERNAME` and `NEON_PASSWORD` once (shared by both HikariCP and Flyway).
5. **Localhost / Dev fallback:** If `NEON_DIRECT_JDBC_URL` is **omitted/commented out**, `spring.flyway.url` falls back to `${spring.datasource.url}`. **Do NOT set `NEON_DIRECT_JDBC_URL=` (empty string)** — Spring Boot `4.2.0`'s `FlywayAutoConfiguration` checks `url != null` (not `hasLength`) and fails to resolve a JDBC driver for `""`.
6. **Sanity check before boot:** Confirm `-pooler` is present in `NEON_JDBC_URL`, absent from `NEON_DIRECT_JDBC_URL`, and `sslmode=require` is set on both.

---

## 2. Health Probes & Cold-Start Resilience (`/actuator/health/*`)

### Exposed Endpoints
`NimbusSecurityConfig` permits `/actuator/health` and `/actuator/health/**` without authentication, while `management.endpoint.health.show-details: when_authorized` hides component names, DB metadata, and error details from unauthenticated callers:

| Endpoint | Included Indicators | Unauthenticated Response | Purpose |
| :--- | :--- | :--- | :--- |
| `GET /actuator/health/liveness` | `livenessState` only | `200 {"status":"UP"}` / `503 {"status":"DOWN"}` | Detects wedged JVM only. **Never** includes DB/Redis so a Neon cold start will not trigger a restart loop. |
| `GET /actuator/health/readiness` | `readinessState`, `db`, `redis` | `200 {"status":"UP"}` / `503 {"status":"DOWN" \| "OUT_OF_SERVICE"}` | Gates inbound traffic until Neon PostgreSQL and Upstash Redis are reachable. |
| `GET /actuator/health` | Primary health group | `200 {"status":"UP"}` (details only with valid Bearer JWT) | Aggregate status check. |

### Recommended Production Probe Tuning (Neon Free Auto-Suspend)
Neon Free compute suspends after ~5 minutes idle (observed worst-case wake-up: `72.8s` after 18 hours idle). Configure container/VM probes so startup waits long enough for a cold Neon wake-up without killing the JVM:
- **Startup / Docker `healthcheck`:** `start_period: 120s`, `interval: 30s`, `timeout: 5s`, `retries: 5` targeting `GET http://127.0.0.1:8080/actuator/health/readiness`.
- **Readiness probe (K8s/reverse proxy):** `GET /actuator/health/readiness`, `periodSeconds: 30`, `timeoutSeconds: 5`, `failureThreshold: 3`. *(Note: Spring Boot's `DataRedisReactiveHealthIndicator` executes 1 Redis `INFO server` command per readiness probe — `30s` uses ~`86.4K` commands/month vs ~`172.8K` at `15s`, protecting Upstash Free's `500K/mo` cap.)*
- **Liveness probe:** `GET /actuator/health/liveness`, `initialDelaySeconds: 60`, `periodSeconds: 30`, `failureThreshold: 3`.
- **Steady-state warm-up:** Once PulseGuard runs 24/7 (`LeaseWorker` + `KEEP_ALIVE_10M`), periodic DB queries prevent long 18h cold-starts.

---

## 3. Neon Backup & Branch Restore Drill (PITR)

Run this drill **before public launch** and **at least quarterly** afterward. Neon Free Tier supports instant copy-on-write branching within its configured restore history window (up to 6 hours on Free; longer on paid plans).

### A. Instant Branch Restore Drill (Zero Production Impact)
1. **Pick a restore timestamp:** Record a UTC timestamp (`T0`) before a test change (or before an accidental migration/delete).
2. **Create a recovery branch in Neon Console (or `neonctl`):**
   - **Console:** `Branches -> Create branch -> Parent: main -> Data: Past state (Timestamp = T0)` -> name it `drill-restore-YYYYMMDD`.
   - **CLI (optional — `neon` or `neonctl` alias; pass RFC 3339 timestamp directly to `--parent`):**
     ```bash
     neon branches create --name drill-restore-20261214 --parent "2026-12-14T15:00:00Z"
     ```
3. **Inspect the restored branch (read-only verification):**
   - Copy the **direct** connection URL of `drill-restore-YYYYMMDD`.
   - Verify Flyway history and critical tables:
     ```sql
     SELECT version, description, success, installed_on FROM flyway_schema_history ORDER BY installed_rank;
     SELECT
       (SELECT count(*) FROM users) AS users_cnt,
       (SELECT count(*) FROM monitors) AS monitors_cnt,
       (SELECT count(*) FROM incidents) AS incidents_cnt,
       (SELECT count(*) FROM incident_memories) AS rag_memories_cnt;
     SELECT extname, extversion FROM pg_extension WHERE extname = 'vector';
     ```
4. **Boot PulseGuard against the branch (staging check):**
   - Point a staging/local run's `NEON_JDBC_URL` and `NEON_DIRECT_JDBC_URL` at `drill-restore-YYYYMMDD`.
   - Confirm startup passes Flyway `validate`, `GET /actuator/health/readiness` returns `200 {"status":"UP"}`, and authenticated `GET /api/v1/monitors` returns expected records.
5. **Clean up the drill branch:**
   - Delete `drill-restore-YYYYMMDD` in Neon Console so Free Tier branch/storage limits stay clean.

### B. Production Cutover & Rollback Procedure (Real Incident)
1. Stop writes (scale backend to `0` or put reverse proxy in maintenance mode).
2. Create a safety branch `pre-recovery-snapshot-YYYYMMDD` from current `main` (preserves forensic state).
3. In Neon Console -> `Branches -> main -> Restore`, restore `main` from the target timestamp (`T0`) or promote the verified recovery branch.
4. Restart PulseGuard backend and verify:
   - `GET /actuator/health/readiness` returns `200`.
   - Authenticated `GET /actuator/health/readiness` shows `db: UP` and `redis: UP`.
   - Latest Flyway migration matches `flyway_schema_history`.
5. **Rollback if recovery is wrong:** Restore `main` back from `pre-recovery-snapshot-YYYYMMDD`.

### C. Portable Logical Backup (`pg_dump` Over Direct Host Only)
For off-Neon archival before destructive migrations (always use the **direct** Neon URL, never `-pooler`; store dumps on `D:` locally):
```bash
# Backup (direct endpoint only)
pg_dump --format=custom --no-owner --no-privileges \
  "postgresql://<NEON_USERNAME>:<NEON_PASSWORD>@ep-<id>.<region>.aws.neon.tech/neondb?sslmode=require" \
  -f D:\backups\pulseguard-YYYYMMDD.dump

# Restore into an empty test branch
pg_restore --clean --if-exists --no-owner --no-privileges \
  --dbname="postgresql://<NEON_USERNAME>:<NEON_PASSWORD>@ep-<branch>.<region>.aws.neon.tech/neondb?sslmode=require" \
  D:\backups\pulseguard-YYYYMMDD.dump
```

---

## 4. Drill Verification Log

| Date (UTC) | Operator | Drill Type | Restore Target (`T0`) | Readiness `200` Verified? | Notes |
| :--- | :--- | :--- | :--- | :--- | :--- |
| _TBD (Owner pre-launch)_ | Sumeet | Neon Branch PITR | _e.g., `T-15m`_ | _Pending_ | Run before Phase-A live deploy |
