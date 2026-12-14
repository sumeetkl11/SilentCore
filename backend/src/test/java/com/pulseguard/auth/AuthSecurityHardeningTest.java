package com.pulseguard.auth;

import com.pulseguard.common.GlobalExceptionHandler;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthSecurityHardeningTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshSessionRepository refreshSessionRepository;

    @MockitoBean
    private StringRedisTemplate stringRedisTemplate;

    private ValueOperations<String, String> valueOps;
    private Map<String, AtomicLong> counters;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        refreshSessionRepository.deleteAll();
        userRepository.deleteAll();
        counters = new ConcurrentHashMap<>();
        valueOps = mock(ValueOperations.class);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.increment(anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            return counters.computeIfAbsent(key, ignored -> new AtomicLong(0)).incrementAndGet();
        });
    }

    @Test
    void twentyFirstAuthBurstReturns429WithRfc7807AndRetryAfterAndIsolatesByIp() throws Exception {
        String ipA = "203.0.113.10";
        String loginBody = "{\"email\":\"nobody@pulseguard.dev\",\"password\":\"WrongPassword123!\"}";

        for (int i = 1; i <= 20; i++) {
            final int attempt = i;
            mockMvc.perform(post("/api/v1/auth/login")
                            .with(req -> { req.setRemoteAddr(ipA); return req; })
                            .header("X-Forwarded-For", "198.51.100." + attempt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginBody))
                    .andExpect(status().isUnauthorized());
        }

        verify(stringRedisTemplate).expire("pulseguard:arl:ip:" + ipA, Duration.ofSeconds(60));

        // Rotating spoofed X-Forwarded-For must NOT bypass rate limit for same remoteAddr
        mockMvc.perform(post("/api/v1/auth/login")
                        .with(req -> { req.setRemoteAddr(ipA); return req; })
                        .header("X-Forwarded-For", "198.51.100.250")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "60"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:pulseguard:error:rate_limited"))
                .andExpect(jsonPath("$.title").value("Rate limit exceeded"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.detail").value("Authentication rate limit exceeded (20 per minute)"))
                .andExpect(jsonPath("$.errorCode").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.instance").value("/api/v1/auth/login"));

        // Guarded sibling endpoints share the per-IP auth limit bucket
        mockMvc.perform(post("/api/v1/auth/register")
                        .with(req -> { req.setRemoteAddr(ipA); return req; })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"x@pulseguard.dev\",\"password\":\"StrongPassword123!\",\"displayName\":\"User X\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "60"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(req -> { req.setRemoteAddr(ipA); return req; })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"dummy-token\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "60"));

        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .with(req -> { req.setRemoteAddr(ipA); return req; })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@pulseguard.dev\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "60"));

        // Different remoteAddr stays unaffected
        mockMvc.perform(post("/api/v1/auth/login")
                        .with(req -> { req.setRemoteAddr("203.0.113.99"); return req; })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isUnauthorized());

        // Non-guarded auth route (logout) is not blocked by AuthRateLimitFilter
        mockMvc.perform(post("/api/v1/auth/logout")
                        .with(req -> { req.setRemoteAddr(ipA); return req; })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"dummy-token\"}"))
                .andExpect(status().isNoContent());

        // CORS preflight permits X-Workspace-Id header
        mockMvc.perform(options("/api/v1/monitors")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization, X-Workspace-Id"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS,
                        org.hamcrest.Matchers.containsString("X-Workspace-Id")));
    }

    @Test
    void springSecurity72HeadersAppearOnResponses() throws Exception {
        for (String path : new String[]{"/api/v1/auth/me", "/api/v1/chaos/target/" + UUID.randomUUID()}) {
            mockMvc.perform(get(path))
                    .andExpect(path.contains("chaos") ? status().isOk() : status().isUnauthorized())
                    .andExpect(header().string("X-Frame-Options", "DENY"))
                    .andExpect(header().string("Content-Security-Policy",
                            "default-src 'self'; frame-ancestors 'none'; base-uri 'self'"))
                    .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                    .andExpect(header().string("Permissions-Policy", "camera=(), microphone=(), geolocation=()"));
        }
    }

    @Test
    void bcrypt12EncodesWithCost12AndMatchesLegacyCost10Hashes() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cost12@pulseguard.dev\",\"password\":\"StrongPassword123!\",\"displayName\":\"Cost 12\"}"))
                .andExpect(status().isCreated());
        assertThat(userRepository.findByEmailIgnoreCase("cost12@pulseguard.dev").orElseThrow().getPasswordHash())
                .startsWith("$2a$12$");

        String legacy10Hash = new BCryptPasswordEncoder(10).encode("LegacyPassword123!");
        assertThat(legacy10Hash).startsWith("$2a$10$");
        assertThat(passwordEncoder.matches("WrongPassword!", legacy10Hash)).isFalse();
        userRepository.save(new UserEntity("legacy10@pulseguard.dev", legacy10Hash, "Legacy User", 25, Instant.now()));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"legacy10@pulseguard.dev\",\"password\":\"LegacyPassword123!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    @Test
    void redisOfflineAndCustomLimitAndMissingBeanBehaveAsContracted() throws Exception {
        when(valueOps.increment(any())).thenThrow(new RedisConnectionFailureException("Upstash offline"));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@pulseguard.dev\",\"password\":\"WrongPassword123!\"}"))
                .andExpect(status().isUnauthorized());

        org.mockito.Mockito.doAnswer(inv -> counters.computeIfAbsent(inv.getArgument(0), k -> new AtomicLong(0)).incrementAndGet())
                .when(valueOps).increment(anyString());
        doThrow(new RedisConnectionFailureException("Expire timeout")).when(stringRedisTemplate).expire(anyString(), any(Duration.class));
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"failopen@pulseguard.dev\",\"password\":\"StrongPassword123!\",\"displayName\":\"Fail Open\"}"))
                .andExpect(status().isCreated());

        StaticListableBeanFactory emptyFactory = new StaticListableBeanFactory();
        AuthRateLimitFilter noRedisFilter = new AuthRateLimitFilter(
                emptyFactory.getBeanProvider(StringRedisTemplate.class), JsonMapper.builder().build(), 2);
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        noRedisFilter.doFilter(new MockHttpServletRequest("POST", "/api/v1/auth/login"), res1, new MockFilterChain());
        assertThat(res1.getStatus()).isEqualTo(200);

        StaticListableBeanFactory bf = new StaticListableBeanFactory();
        bf.addBean("redis", stringRedisTemplate);
        AuthRateLimitFilter customFilter = new AuthRateLimitFilter(
                bf.getBeanProvider(StringRedisTemplate.class), JsonMapper.builder().build(), 2);
        counters.clear();
        org.mockito.Mockito.reset(stringRedisTemplate);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOps);
        for (int i = 0; i < 3; i++) {
            MockHttpServletResponse r = new MockHttpServletResponse();
            customFilter.doFilter(new MockHttpServletRequest("POST", "/api/v1/auth/login"), r, new MockFilterChain());
            assertThat(r.getStatus()).isEqualTo(i < 2 ? 200 : 429);
        }
    }

    @Test
    void globalExceptionHandlerAppendsRetryAfter60OnlyForRateLimited() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        ResponseEntity<ProblemDetail> rateLimited = handler.handlePulseGuard(
                new PulseGuardException(ErrorCode.RATE_LIMITED, "Rate limit exceeded"),
                new MockHttpServletRequest("POST", "/api/v1/monitors"));
        assertThat(rateLimited.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(rateLimited.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("60");
        assertThat(rateLimited.getBody()).isNotNull();
        assertThat(rateLimited.getBody().getProperties()).containsEntry("errorCode", "RATE_LIMITED");

        ResponseEntity<ProblemDetail> conflict = handler.handlePulseGuard(
                new PulseGuardException(ErrorCode.CONFLICT, "Already exists"),
                new MockHttpServletRequest("POST", "/api/v1/monitors"));
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(conflict.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isNull();
    }
}
