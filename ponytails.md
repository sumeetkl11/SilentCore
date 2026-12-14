
> /ponytail-audit

○ Thought for 1m 37s (Initial assumption suggested the scheduler check relied solel...) 
● Ran 2 commands (Get-ChildItem -Recur... ×2)
● Explored 4 files (README.md, compose.yaml, pom.xml, +1)
… 43 more actions (37 reads, 6 commands: 2 failed) …
● Explored 11 files (AlertChannelController.java, SchedulerControlService.java, Wor...) 
● Ran 2 commands (Get-ChildItem -Recur... ×2) (ctrl+o to expand)

▸ Thought for 15s, 2.5k tokens

  What this repo does:
  PulseGuard ek full-stack API uptime, 10-minute keep-alive, aur JSON schema drift      
  (silent failure) monitoring platform hai. Backend Java 21 + Spring Boot 4.2
  (backend/pom.xml) par chalta hai (Neon Postgres + pgvector, Upstash Redis, Aiven      
  Kafka, Resend, optional Gemini), aur frontend React 19 + Vite + TypeScript
  (frontend/package.json) par hai.

  Assumed load:
  Single-node production deployment (compose.prod.yaml) with multiple users, team       
  workspaces, aur periodic background probing (har 5s me up to 20 due monitors via      
  virtual threads).
  ──────
  Must fix

  1. SSRF-blocked probes crash with NullPointerException
  (backend/src/main/java/com/pulseguard/checker/SafeHttpProber.java:85-92, L206-L209)   
      • What this is: Jab SsrfGuard kisi target URL ko block karta hai ya DNS se koi    
      IP nahi milti, probe() failure(...) helper ko call karta hai.
      • Problem: probe() tls parameter me null pass karta hai, aur failure() bina       
      null check kiye tls.daysRemaining(), tls.issuer(), aur tls.expiresAt() call kar   
      deta hai. Abhi isi wajah se SafeHttpProberTest.
      blocksSsrfTargetsBeforeSendingAnyHttpTraffic fail ho raha hai (129 tests me se    
      1 error).
      • Fix: failure() me tls == null ? TlsInfo.EMPTY : tls use karein.
      • If we skip it: Har SSRF-blocked probe ya empty DNS result par worker crash      
      hoga instead of SSRF_BLOCKED check result record karne ke.
  2. Scheduler pause/resume is broken for team workspaces
  (backend/src/main/java/com/pulseguard/checker/LeaseWorker.java:172,
  backend/src/main/java/com/pulseguard/scheduler/SchedulerControlService.java:41-47,    
  L65-L85)
      • What this is: Users apne workspace ka background scheduler pause ya resume      
      kar sakte hain taaki probes aur quota save ho.
      • Problem: SchedulerControlService.updateStatus() team workspaces ke liye
      setting ko wsId key se save karta hai, lekin LeaseWorker.leaseBatch()
      pauseProbe.isSchedulerEnabled(m.getUserId()) call karta hai jo sirf userId se     
      lookup karta hai. Isliye team workspace me scheduler pause karne par bhi
      monitors probe hote rehte hain, aur personal scheduler pause karne par user ke    
      banaye team monitors bhi ruk jaate hain.
      • Fix: SchedulerPauseProbe.isSchedulerEnabled ko (UUID workspaceId, UUID
      userId) pass karein aur workspaceId (fallback userId) se setting check karein.    
      • If we skip it: Team workspaces me scheduler pause kaam nahi karega aur
      unwanted probes/alerts chalte rahenge.
  3. DNS rebinding / TOCTOU gap after SSRF check
  (backend/src/main/java/com/pulseguard/checker/SafeHttpProber.java:84-111,
  backend/src/main/java/com/pulseguard/alert/WebhookAlertClient.java:49-71)
      • What this is: SsrfGuard target URL ka DNS resolve karke
      private/loopback/metadata IPs (127.0.0.1, 169.254.169.254, etc.) ko block karta   
      hai before probing ya webhook bhejne se pehle.
      • Problem: SsrfGuard.validateAndResolveAddresses() IPs check karne ke baad        
      SafeHttpProber aur WebhookAlertClient wapas hostname wali URI HttpClient ko       
      dete hain, jo apna naya DNS lookup karta hai. Ek attacker DNS server pehli        
      lookup par public IP aur dusri par 169.254.169.254 return karke SSRF bypass kar   
      sakta hai.
      • Fix: Resolved IP par connect karein (HTTP ke liye IP URI + Host header, ya      
      HTTPS ke liye custom SocketFactory/SNI-preserving client jaise Apache
      HttpClient / OkHttp custom Dns ke saath) taaki wahi validated IP use ho.
      • If we skip it: DNS rebinding attack se internal cloud metadata ya local
      services probe ki ja sakti hain.
  4. Auth rate limiter trusts spoofable X-Forwarded-For header
  (backend/src/main/java/com/pulseguard/auth/AuthRateLimitFilter.java:54, L85-L92)      
      • What this is: Login, register, refresh, aur forgot-password endpoints par 20    
      requests/minute per IP ka rate limit lagata hai.
      • Problem: extractClientIp() seedha X-Forwarded-For header ki pehli IP le leta    
      hai. Koi bhi client har request par X-Forwarded-For: 1.2.3.4 (random IP) bhej     
      kar rate limit ko poori tarah bypass kar sakta hai.
      • Fix: Spring ke ForwardHeaderFilter / server.forward-headers-
      strategy=framework par bharosa karein (trusted proxy config ke saath) aur req.    
      getRemoteAddr() use karein, ya X-Forwarded-For me right-most untrusted IP lein.   
      • If we skip it: Brute-force login, password reset spam, aur account
      registration abuse ko rate limiter nahi rok payega.
  5. CORS blocks X-Workspace-Id header on cross-origin requests
  (backend/src/main/java/com/pulseguard/auth/NimbusSecurityConfig.java:79,
  frontend/src/shared/api/apiClient.ts:97-100)
      • What this is: Frontend har authenticated request me active workspace select     
      karne ke liye X-Workspace-Id header bhejta hai.
      • Problem: NimbusSecurityConfig.corsConfigurationSource() me allowedHeaders       
      sirf List.of("Authorization", "Content-Type") hai. Jab frontend aur backend       
      alag origins par honge (jiske liye PULSEGUARD_CORS_ORIGIN bana hai), browser      
      OPTIONS preflight me X-Workspace-Id ko reject kar dega.
      • Fix: config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-      
      Workspace-Id")) add karein.
      • If we skip it: Cross-origin production deployment par workspace-scoped har      
      API call CORS error se fail ho jayegi.
  6. OAuth2 users cannot delete their own account
  (backend/src/main/java/com/pulseguard/auth/AuthService.java:202-210,
  backend/src/main/java/com/pulseguard/auth/OAuth2SuccessHandler.java:142)
      • What this is: Authenticated user apna account delete kar sake iske liye
      deleteAccount() method hai.
      • Problem: OAuth2SuccessHandler Google/GitHub se bane users ko passwordHash =     
      null ke saath save karta hai, aur deleteAccount() check karta hai user.
      getPasswordHash() == null || !passwordEncoder.matches(...). Isliye OAuth2 user    
      kabhi apna account delete nahi kar sakta.
      • Fix: Agar user.getPasswordHash() == null hai toh password check skip karein     
      (ya explicit email/confirmation token check use karein).
      • If we skip it: OAuth2 se sign up karne wale users ke liye account deletion      
      permanently broken rahega.

  ──────
  Should fix

  7. New HttpClient built and shut down on every single probe
  (backend/src/main/java/com/pulseguard/checker/SafeHttpProber.java:94-109)
      • What this is: SafeHttpProber.probe() har HTTP check ke liye HttpClient.
      newBuilder()...build() karta hai aur try-with-resources me client.shutdownNow()   
      chalata hai.
      • Problem: Har 5 second me up to 20 probes (plus checkNow aur journey steps) ke   
      liye naya selector thread, connection pool, aur TLS context banta aur destroy     
      hota hai.
      • Fix: Ek shared HttpClient instance (ya sslContext == null ke liye singleton)    
      reuse karein aur sirf per-request timeouts set karein.
      • If we skip it: Monitor count badhne par unnecessary CPU, thread churn, aur      
      memory pressure badhega.
  8. RollupAndRetentionService loads all raw check rows into JVM memory
  (backend/src/main/java/com/pulseguard/checker/RollupAndRetentionService.java:55-83)   
      • What this is: Har 5 minute me pichle aur current ghante ke check_results        
      aggregate karke check_rollups table update karta hai.
      • Problem: aggregateHour() poore ghante ke sabhi monitors ke CheckResultEntity    
      rows DB se memory me load karta hai aur Java me group/sort karta hai.
      • Fix: PostgreSQL me native SQL aggregation (COUNT(*), FILTER (WHERE outcome =    
      'SUCCESS'), PERCENTILE_CONT(0.95)) use karein.
      • If we skip it: Zyada monitors hone par Neon Postgres se unnecessary network     
      egress aur JVM heap spike hoga.
  9. Alert incident links hardcode https://app.pulseguard.dev
  (backend/src/main/java/com/pulseguard/alert/AlertConsumer.java:97-100)
      • What this is: Email/webhook alerts me incident details page ka link bhejta      
      hai.
      • Problem: buildIncidentUrl() me "https://app.pulseguard.dev/incidents/"
      hardcoded hai, jabki baaki services (WorkspaceService,
      PasswordResetAndVerifyService) pulseguard.app.base-url inject karti hain.
      • Fix: @Value("${pulseguard.app.base-url:http://localhost:5173}") inject karke    
      URL banayein.
      • If we skip it: Self-hosted ya custom-domain deployments par alert emails ke     
      links galat domain par jayenge.
  10. Unused SSE endpoint /api/v1/stream/events with incompatible browser auth
  (backend/src/main/java/com/pulseguard/common/StreamController.java:28-35)
      • What this is: Real-time monitor updates stream karne ke liye Server-Sent        
      Events (SSE) endpoint.
      • Problem: Frontend me stream/events ya EventSource ka koi usage nahi hai, aur    
      endpoint @AuthenticationPrincipal Jwt (Bearer header) + X-Workspace-Id header     
      maangta hai jo browser ka native EventSource bhej hi nahi sakta.
      • Fix: Agar future me use nahi karna toh StreamController aur RealtimeEventBus    
      delete karein, ya short-lived query ticket / fetch streaming use karein.
      • If we skip it: Dead endpoint aur StateMachineConsumer me unused event
      publishing maintain karni padegi.

  ──────
  Nice to have

  11. Duplicate monitor DB lookup per alert
  (backend/src/main/java/com/pulseguard/alert/AlertConsumer.java:68, L86, L104)
      • What this is: dispatchStateAlert aur dispatchDriftEvent monitorRepository.      
      findById() call karke targetUrl nikalte hain, aur phir dispatch() dubara
      findById() call karke workspaceId nikalta hai.
      • Problem: Har alert par ek hi monitor row 2 baar query hoti hai.
      • Fix: Pehle lookup se hi workspaceId aur targetUrl dono pass kar dein.
      • If we skip it: Har alert par ek extra DB round-trip hota rahega.
  12. Duplicated event dedup map and Redis eviction helper
  (backend/src/main/java/com/pulseguard/checker/StateMachineConsumer.java:57-63,        
  backend/src/main/java/com/pulseguard/drift/DriftConsumer.java:57-63)
      • What this is: Dono Kafka consumers me MAX_SEEN_EVENTS = 1024 wala
      LinkedHashMap aur evictDashboardCache() method same likha hai.
      • Problem: Same logic do jagah maintain ho raha hai.
      • Fix: Dono ko ek chhote shared helper me merge kar sakte hain.
      • If we skip it: Koi runtime bug nahi, bas thoda extra boilerplate hai.

  ──────
  Verdict: Fix #1 (failing test & NPE crash), #2 (broken team scheduler pause), aur     
  #3–#6 (SSRF DNS rebinding, rate-limit spoof, CORS header, OAuth2 account delete)      
  pehle; baaki sab healthy aur clean architecture par hai.
  Lean: ~110 lines removable (StreamController + RealtimeEventBus + duplicated
  consumer helpers), 0 dependencies.
  Not checked: Live cloud integrations (Neon Postgres, Upstash Redis, Aiven Kafka,      
  Resend, Google Gemini) aur backend/src/main/resources/db/migration/*.sql ke saare     
  individual SQL files line-by-line run nahi kiye gaye; frontend me npm run typecheck   
  aur npm run build pass hue, par frontend UI runtime tests repo me nahi hain.
