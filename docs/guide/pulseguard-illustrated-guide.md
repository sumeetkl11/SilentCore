# PulseGuard â€” Poora System Kaise Kaam Karta Hai (Illustrated Walkthrough)

> [!TIP]
> **Live Localhost Ready:** Aapka frontend (`http://localhost:5173/monitors`) aur Spring Boot backend (`http://localhost:8080`) abhi side mein live chal rahe hain. Aap saath-saath har screen khol kar dekh sakte hain.

PulseGuard sirf ek simple uptime pinger nahi hai. Yeh **do problems** ek saath solve karta hai:
1. **Sleep Prevention (10-Minute Keep-Alive):** Free-tier hobby deployments (jaise Vercel/Render) ko idle sleep hone se bachana.
2. **Silent `200 OK` Failure Detection:** Aisi APIs ko pakadna jo HTTP `200 OK` return karti hain, lekin unke JSON response ka structure silently toot chuka hota hai (missing field, type flip, ya HTML error page).

---

## 1. End-to-End Architecture (Kaun Si Cheez Kahan Judti Hai)

```mermaid
flowchart LR
    UI["React 19 + Vite 8 SPA (localhost:5173)"] -->|"JWT + TanStack Query (15s poll)"| API["Spring Boot 4.2 REST API (:8080)"]
    API -->|"AES-256-GCM + SSRF Guard"| DB[("Neon Postgres 18.7 + pgvector")]
    API -->|"Rate Limit + Dash Cache (15s)"| REDIS[("Upstash Redis")]
    SCH["LeaseWorker (5s poll, SKIP LOCKED)"] -->|"Java 21 Virtual Threads"| PROBE["SafeHttpProber (1 MB cap, TLS check)"]
    PROBE -->|"Target URL / Chaos Target"| TARGET["Monitored API"]
    SCH -->|"pulseguard.check.results"| KAFKA[("Aiven Kafka (3 topics)")]
    KAFKA --> SM["StateMachineConsumer (UP / DEGRADED / DOWN)"]
    KAFKA --> DRIFT["DriftConsumer (Zero-PII Schema AST)"]
    SM -->|"pulseguard.state.alerts"| ALERT["AlertConsumer (15m Redis Cooldown)"]
    DRIFT -->|"pulseguard.drift.events"| ALERT
    ALERT -->|"Resilience4j CircuitBreaker"| OUT["Resend Email / Safe Webhook"]
    DRIFT -->|"pgvector Top-3 RAG + Cache"| AI["Gemini AI (gemini-4-hydrogen + embedding-001)"]
```

**Backend + Cloud Split (RAM Bachane Ke Liye):**
- **Local Machine (`D:\codes\PulseGuard`):** Sirf Spring Boot backend (`:8080`) aur Vite frontend (`:5173`) chalte hain. Local Docker ki zaroorat nahi padti.
- **Neon PostgreSQL 18.7 (`pgvector`):** Users, refresh sessions, monitors, check rollups, schema baselines, incidents, aur `768d` incident memory vectors store hote hain. Flyway startup par `3` migrations validate karta hai.
- **Upstash Redis:** Sirf high-speed checks aur budget protection ke liye use hota hai â€” `15s` dashboard summary cache, `60/min` mutation rate limit, `15m` alert cooldown lock, aur `24h` AI explanation cache. Steady-state `UP -> UP` checks par Redis ko **zero writes** jaate hain.
- **Aiven Kafka (`SASL_SSL`):** Teeno pipelines ko decouple karta hai â€” `pulseguard.check.results`, `pulseguard.state.alerts`, aur `pulseguard.drift.events`.

---

## 2. Authentication, Security & Rate Limiting

![PulseGuard Login Screen](./assets/01-login.png)

### Kya Kaam Karta Hai:
User ko apna personal workspace deta hai jahan har monitor, incident, alert channel, aur AI call strictly uske `userId` se isolated rehta hai.

### Kaise Kaam Karta Hai:
- **JWT + Single-Flight Refresh ([NimbusSecurityConfig.java](file:///D:/codes/PulseGuard/backend/src/main/java/com/pulseguard/auth/NimbusSecurityConfig.java), [AuthService.java](file:///D:/codes/PulseGuard/backend/src/main/java/com/pulseguard/auth/AuthService.java)):**
  - Login ya Register (`/register`, user quota `25`) par backend **15-minute** ka stateless `HS256` access JWT aur **7-day** ka refresh token issue karta hai.
  - Database mein refresh token ka **SHA-256 hash** save hota hai, plain token nahi.
  - Agar purana refresh token dubara use ho (`TOKEN_REUSED` replay attack), backend us user ke saare active sessions revoke kar deta hai.
  - Frontend mein [apiClient.ts](file:///D:/codes/PulseGuard/frontend/src/shared/api/apiClient.ts) `401` aane par single-flight refresh chalata hai taaki parallel API calls ek saath fail na hon.
- **Encrypted Headers ([AesGcmCryptoService.java](file:///D:/codes/PulseGuard/backend/src/main/java/com/pulseguard/common/AesGcmCryptoService.java)):**
  - Monitor banate waqt jo custom auth headers (`Authorization`, API keys, max 20 headers) diye jaate hain, wo **AES-256-GCM** (fresh 12-byte random IV) se encrypt hokar DB mein save hote hain. UI ko sirf `headerNamesPreview` dikhta hai, secrets nahi.
- **SSRF Protection ([SsrfGuard.java](file:///D:/codes/PulseGuard/backend/src/main/java/com/pulseguard/common/SsrfGuard.java)):**
  - Kisi bhi URL ko probe karne se pehle DNS resolve karke loopback (`127.0.0.1`), private IPs (`RFC1918`), cloud metadata (`169.254.169.254`), multicast, IPv6 ULA/NAT64/Teredo ko block karta hai. Sirf Chaos Simulator ke exact `/api/v1/chaos/target` dev endpoint ko strict allowlist par permission milti hai.
- **Mutation Rate Limiter ([UserRateLimiter.java](file:///D:/codes/PulseGuard/backend/src/main/java/com/pulseguard/common/UserRateLimiter.java)):**
  - `POST`/`PUT`/`DELETE` requests par Redis counter `pulseguard:rl:{userId}` chalta hai (`60` mutations/min default -> `429 RATE_LIMITED`). Redis down ho toh app crash ki jagah fail-open rehti hai.

---

## 3. Monitors Dashboard & 10-Minute Keep-Alive

![Monitors Dashboard](./assets/02-monitors.png)

### Kya Kaam Karta Hai:
Ek jagah par sabhi endpoints ka live health status (`Up`, `Degraded`, `Confirmed down`, `Recovered`, `Paused`, `Pending`), 10-minute Keep-Alive badge, instant `Check now` button, aur search/filters dikhata hai.

### Kaise Kaam Karta Hai:
- **2 Monitor Presets ([MonitorService.java](file:///D:/codes/PulseGuard/backend/src/main/java/com/pulseguard/monitor/MonitorService.java)):**
  - **`KEEP_ALIVE_10M` (`10m Keep-Alive`):** Backend force-lock karke har **600 seconds (10 minutes)** mein ping bhejta hai taaki Vercel/Render jaise hobby apps cold-sleep na hon.
  - **`STANDARD`:** Custom interval **`30s` se `86400s`** tak set kar sakte hain (`degradedLatencyMs < timeoutMs` validation ke saath).
- **Dashboard Cache:** Monitor list ko `pulseguard:dash:{userId}` mein **15 seconds** ke liye cache kiya jaata hai, jisse Neon aur Upstash dono par kam load padta hai.
- **Top-Right Scheduler Control (`Scheduler active / paused`):**
  - Ye global kill-switch **side-project free-tier quotas bachane** ke liye hai. Jab aap kaam nahi kar rahe, ek click se background polling pause ho jaati hai (Neon CU-hours aur Upstash commands save hote hain), jabki manual **`Check now`** button pause mode mein bhi turant probe aur drift check chalata hai.

---

## 4. Monitor Detail, Virtual Threads Probing & State Machine

![Monitor Detail Page](./assets/03-monitor-detail.png)

### Kya Kaam Karta Hai:
Har monitor ki **Latest latency**, **48h uptime**, **TLS certificate remaining days**, **Schema baseline version (`v1 (5 samples)`)**, hourly rollups, aur recent raw check history dikhata hai.

### Behind the Scenes â€” Check Cycle (`5s` Tick):

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> UP: "2xx & Latency <= threshold"
    UP --> DEGRADED: "1 slow check / single fail"
    DEGRADED --> UP: "Healthy check"
    DEGRADED --> CONFIRMED_DOWN: "3 consecutive failures -> DOWNTIME Incident + Alert"
    CONFIRMED_DOWN --> RECOVERED: "Healthy check -> Auto Resolve + Recovery Alert"
    RECOVERED --> UP: "Next healthy check"
```

1. **Lease Locking ([LeaseWorker.java](file:///D:/codes/PulseGuard/backend/src/main/java/com/pulseguard/checker/LeaseWorker.java)):** Har 5 seconds mein PostgreSQL `FOR UPDATE SKIP LOCKED` query ek batch (`20` due monitors) ko `30s` lease deti hai taaki duplicate checks na chalen.
2. **Java 21 Virtual Threads + Safe Probing ([SafeHttpProber.java](file:///D:/codes/PulseGuard/backend/src/main/java/com/pulseguard/checker/SafeHttpProber.java)):** Har HTTP probe ek lightweight Virtual Thread par chalta hai:
   - `Redirect.NEVER` (SSRF bypass rokne ke liye redirects follow nahi karta)
   - `5s` connect timeout aur `<= 10s` read timeout
   - **1 MB streaming byte cap** (bade response se OOM rokne ke liye `BODY_TOO_LARGE` error)
   - HTTPS endpoints se `X509Certificate` padh kar `sslDaysRemaining` nikalta hai; `<= 14 days` bache hon toh `SSL_EXPIRY` incident khulta hai.
3. **Retention & Rollups:** Hourly aggregator `check_rollups` (`p95LatencyMs`, `uptimePercent`) save karta hai aur **48 hours** se purane raw `check_results` delete karta hai.

---

## 5. Built-In Chaos Simulator (Live Testing Studio)

![Chaos Simulator](./assets/04-chaos.png)

### Kya Kaam Karta Hai:
Bina kisi external API ko tode, aap apni dashboard par har failure mode test kar sakte hain. Endpoint `http://localhost:8080/api/v1/chaos/target` ko ek click se fault injection mode mein badla jaa sakta hai:

| Chaos Mode | Target Response Behaviour | System Impact |
| :--- | :--- | :--- |
| **`HEALTHY_JSON`** | `HTTP 200` valid order + tracking JSON | Baseline learning (`v1`) aur recovery |
| **`HTTP_500`** | `HTTP 500 Internal Server Error` | 3 fails ke baad `CONFIRMED_DOWN` + `DOWNTIME` incident |
| **`LATENCY_3S`** | `3,000 ms` delay ke baad `HTTP 200` | `DEGRADED` latency trigger (`> 1500 ms` default) |
| **`SCHEMA_BREAK_MISSING_FIELD`** | `HTTP 200`, lekin required `$.data.tracking_id` gayab | `BREAKING` `SCHEMA_DRIFT` incident |
| **`SCHEMA_BREAK_TYPE_FLIP`** | `HTTP 200`, field ka data type incompatible | `BREAKING` `SCHEMA_DRIFT` incident |
| **`NON_JSON_HTML`** | `HTTP 200` ke saath HTML error page | Silent failure / `BREAKING` schema drift |

---

## 6. Zero-PII Schema Drift Engine & Incidents

![Incidents List](./assets/05-incidents.png)

### Zero-PII Rule Kya Hai?
PulseGuard aapki API ke response values (jaise customer naam, emails, order IDs, amounts) **kabhi database mein store nahi karta aur na hi AI ko bhejta hai**.

### Kaise Kaam Karta Hai ([SchemaInferer.java](file:///D:/codes/PulseGuard/backend/src/main/java/com/pulseguard/drift/SchemaInferer.java), [SchemaDriftClassifier.java](file:///D:/codes/PulseGuard/backend/src/main/java/com/pulseguard/drift/SchemaDriftClassifier.java)):

```mermaid
flowchart TD
    RESP["HTTP 2xx JSON Body"] --> AST["SchemaInferer -> SchemaAstNode (Types & Paths ONLY, Values Discarded)"]
    AST -->|"Samples 1..5"| LEARN["LEARNING -> Locks Active Baseline v1 (SHA-256 fingerprint)"]
    AST -->|"After v1 locked"| DIFF["SchemaDriftClassifier compares Live AST vs Baseline"]
    DIFF -->|"NONE"| OK["Normal Check"]
    DIFF -->|"INFO / WARNING"| WARN["New field / Nullable flip / INTEGER -> NUMBER"]
    DIFF -->|"BREAKING"| INC["Required field removed (ratio 1.0) / Type flip / Non-JSON 200 OK"]
    INC --> EVENT["Open SCHEMA_DRIFT Incident + Kafka pulseguard.drift.events"]
```

- **Baseline Learning (`N = 5` samples):** Pehle 5 healthy `2xx` JSON checks se system har field ka type aur `presenceRatio` seekhta hai. 5ve check par **Baseline `v1`** lock ho jaata hai.
- **Dynamic Map Guard:** Agar kisi JSON object mein `> 50` dynamic keys hon (jaise ID-keyed maps), engine use `MAP` mein collapse karta hai taaki false-positive drift na aaye.
- **Severity Rules:**
  - **`BREAKING`:** Koi required field (`presenceRatio == 1.0`) gayab ho jaye (`REQUIRED_FIELD_REMOVED`), incompatible type/container flip ho, ya `200 OK` mein JSON ki jagah HTML aa jaye.
  - **`WARNING`:** Nullable flip ya `INTEGER -> NUMBER` widening.
  - **`INFO`:** Naya field add ho ya optional field omit ho.

---

## 7. Incident Detail, Structural Diff & Grounded Gemini AI + `pgvector` RAG

![Incident Detail with Diff and AI Explanation](./assets/06-incident-detail.png)

### Kya Kaam Karta Hai:
Ek hi screen par engineer ko **exact broken JSON path**, **AI root-cause analysis**, **Accept New Baseline** (intentional API update ko `v2` promote karne ke liye), aur **Resolve incident** note likhne ka option milta hai.

### Kaise Kaam Karta Hai ([DriftExplainerService.java](file:///D:/codes/PulseGuard/backend/src/main/java/com/pulseguard/ai/DriftExplainerService.java), [IncidentMemoryService.java](file:///D:/codes/PulseGuard/backend/src/main/java/com/pulseguard/ai/IncidentMemoryService.java)):
1. **Structural Schema Diff (`JsonSchemaDiffView`):** Deterministic JSON path table dikhata hai (e.g. `$.data.tracking_id`, `REQUIRED_FIELD_REMOVED`, `STRING -> MISSING`, `Breaking`) aur ek immutable `Fingerprint` SHA-256 dikhata hai.
2. **RAG Similar-Incident Memory (`pgvector` HNSW):** Jab user kisi incident ko root-cause note ke saath resolve karta hai, `gemini-embedding-001` us note ka **768-dimension vector** Neon `pgvector` table (`incident_memories`) mein save karta hai. Agli baar explain chalate waqt system **`WHERE user_id = ?`** filter ke saath top-3 milte-julte past incidents nikalta hai.
3. **Grounded Gemini Explanation:** `gemini-4-hydrogen` ko sirf value-free diff + past user fix notes bheje jaate hain. Output structured bullet points aur cited paths return karta hai.
4. **Cost Control (`24h` Redis Cache + `503` Safe Fallback):** Same `diffFingerprint` dubara explain karne par Redis se cached response aata hai (zero Gemini spend). Agar `GOOGLE_API_KEY` missing ho, toh clean `503 AI_DISABLED` aata hai â€” core monitoring bina ruke chalti rehti hai.
5. **Accept New Baseline:** Agar API team ne jaan-boojh kar field hataya tha, toh ek click se `candidateSchemaAst` atomically **`v2`** baseline ban jaata hai aur open drift incident close ho jaata hai.

---

## 8. Alert Channels (Resend Email + Webhook + Cooldown + Circuit Breaker)

![Alert Channels Screen](./assets/07-alerts.png)

### Kya Kaam Karta Hai:
Personal **Resend email** ya **Webhook URL** add karne, **15-minute cooldown** set karne, aur **`Test`** button se delivery check karne ki screen.

### Kaise Kaam Karta Hai ([AlertConsumer.java](file:///D:/codes/PulseGuard/backend/src/main/java/com/pulseguard/alert/AlertConsumer.java)):
1. **Deduplication Cooldown:** Jab `pulseguard.state.alerts` ya `pulseguard.drift.events` par event aata hai, worker Redis mein `SET pulseguard:cooldown:{monitorId}:{kind} 1 NX EX {seconds}` lock lagata hai. Agar usi monitor par cooldown window ke andar dubara failure aaye, toh mail spam nahi hota (`SUPPRESSED_COOLDOWN` record hota hai).
2. **Circuit Breaker (`Resilience4j 2.4.0`):** Resend API (`resend-java 4.33.0`) ya user webhook (`webhookAlert` + `SsrfGuard`) slow ya down ho toh `@CircuitBreaker` trip hokar `CIRCUIT_OPEN` status log karta hai taaki Kafka consumer block na ho.

---

## 9. AI Usage & Cost Observability

![AI Usage Screen](./assets/08-ai-usage-live.png)

### Kya Kaam Karta Hai:
Har `gemini-4-hydrogen` aur `gemini-embedding-001` call ka audit trail dikhata hai:
- **Metrics:** Total tokens, **Cache hit rate** (`Cache hit` vs `Live call`), Estimated USD cost, aur total logged invocations.
- **Direct Incident Link:** Har row mein clickable Incident ID hoti hai jisse aap seedha us drift incident ke diff par ja sakte hain.

---

## Quick Verification Snapshot (Current Workspace)

- **Backend Test Suite (`.\mvnw.cmd -B test`):** `88` tests passed (`0` failures, `0` errors, `0` skipped).
- **Frontend (`npm run typecheck; npm run build`):** `tsc --noEmit` + Vite `2364` modules clean pass.
- **Database & Brokers:** Neon Postgres 18.7 (`3/3` Flyway migrations), Upstash Redis, aur Aiven Kafka live connected.
- **Browser Walkthrough:** `guide-demo@pulseguard.dev` ke saath login -> register -> Chaos `HEALTHY_JSON` -> `10m Keep-Alive` `v1` baseline -> `SCHEMA_BREAK_MISSING_FIELD` -> AI explanation -> `/alerts` -> `/ai-usage` **0 console errors** aur **0 HTTP >= 400 errors** ke saath verified.

