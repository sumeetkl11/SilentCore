package com.pulseguard.monitor;

import com.pulseguard.auth.AuthDtos.AuthSessionDto;
import com.pulseguard.auth.AuthDtos.LoginRequest;
import com.pulseguard.auth.AuthDtos.RegisterRequest;
import com.pulseguard.auth.AuthService;
import com.pulseguard.auth.RefreshSessionRepository;
import com.pulseguard.auth.UserEntity;
import com.pulseguard.auth.UserRepository;
import com.pulseguard.common.AesGcmCryptoService;
import com.pulseguard.monitor.MonitorEntity.HealthState;
import com.pulseguard.monitor.MonitorEntity.HttpMethod;
import com.pulseguard.monitor.MonitorEntity.PresetMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MonitorServiceTest {

    private static final String CHAOS_URL = "http://localhost:8080/api/v1/chaos/target";

    @Autowired private MockMvc mockMvc;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private AuthService authService;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshSessionRepository refreshSessionRepository;
    @Autowired private MonitorRepository monitorRepository;
    @Autowired private AesGcmCryptoService cryptoService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    @MockitoBean private StringRedisTemplate stringRedisTemplate;
    private ValueOperations<String, String> valueOps;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        monitorRepository.deleteAll();
        refreshSessionRepository.deleteAll();
        userRepository.deleteAll();
        valueOps = mock(ValueOperations.class);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOps);
    }

    @Test
    void createsMonitorEncryptsHeadersAndMasksValues() throws Exception {
        String token = register("owner@pulseguard.dev").accessToken();
        String body = """
                {"name":"Billing API","targetUrl":"%s","httpMethod":"POST","requestBody":"{\\"ping\\":true}",
                "headers":{"Authorization":"Bearer secret-xyz","x-api-key":"key-999"},
                "presetMode":"STANDARD","intervalSeconds":60,"degradedLatencyMs":1200,"timeoutMs":5000,"driftDetectionEnabled":true}
                """.formatted(CHAOS_URL);

        MvcResult created = postMonitor(token, body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.healthState").value("PENDING"))
                .andExpect(jsonPath("$.headerNamesPreview.length()").value(2))
                .andExpect(jsonPath("$.activeBaseline").isEmpty())
                .andExpect(jsonPath("$.recentRollups").isEmpty())
                .andReturn();

        String json = created.getResponse().getContentAsString();
        assertThat(json).doesNotContain("secret-xyz").doesNotContain("key-999");

        UUID monitorId = UUID.fromString(jsonMapper.readTree(json).get("id").asString());
        MonitorEntity saved = monitorRepository.findById(monitorId).orElseThrow();
        assertThat(saved.getHeaderNamesPreview()).containsExactlyInAnyOrder("Authorization", "x-api-key");
        assertThat(cryptoService.decryptJsonMap(saved.getEncryptedHeaders()))
                .containsExactlyInAnyOrderEntriesOf(Map.of("Authorization", "Bearer secret-xyz", "x-api-key", "key-999"));

        getMonitors(token, "/" + monitorId).andExpect(status().isOk())
                .andExpect(jsonPath("$.requestBody").value("{\"ping\":true}"));
    }

    @Test
    void enforcesKeepAlivePresetValidationsSsrfAndQuota() throws Exception {
        UserEntity limited = userRepository.save(new UserEntity(
                "quota@pulseguard.dev", passwordEncoder.encode("StrongPassword123!"), "Quota", 1, Instant.now()));
        String token = authService.login(new LoginRequest(limited.getEmail(), "StrongPassword123!")).accessToken();
        String keepAlive = monitorJson("Keep-Alive", CHAOS_URL, "GET", null, "KEEP_ALIVE_10M", 45, 1500, 8000);

        postMonitor(token, keepAlive).andExpect(status().isCreated()).andExpect(jsonPath("$.intervalSeconds").value(600));
        postMonitor(token, keepAlive).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.errorCode").value("QUOTA_EXCEEDED"));

        String regular = register("rules@pulseguard.dev").accessToken();
        postMonitor(regular, monitorJson("BadGet", CHAOS_URL, "GET", "oops", "STANDARD", 60, 500, 3000))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"));
        postMonitor(regular, monitorJson("BadLat", CHAOS_URL, "GET", null, "STANDARD", 60, 5000, 5000))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"));
        postMonitor(regular, monitorJson("Meta", "http://169.254.169.254/latest/meta-data", "GET", null, "STANDARD", 60, 500, 3000))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.errorCode").value("SSRF_BLOCKED"));
    }

    @Test
    void supportsUpdatePauseResumeRotateHeadersTenantIsolationDeleteAndFiltering() throws Exception {
        String owner = register("crud@pulseguard.dev").accessToken();
        String other = register("other@pulseguard.dev").accessToken();
        MvcResult created = postMonitor(owner, monitorJson("Primary", CHAOS_URL, "GET", null, "STANDARD", 60, 500, 3000))
                .andExpect(status().isCreated()).andReturn();
        String id = jsonMapper.readTree(created.getResponse().getContentAsString()).get("id").asString();

        mockMvc.perform(put("/api/v1/monitors/{id}", id).header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paused\":true,\"headers\":{\"X-New\":\"rotated-secret\"},\"presetMode\":\"KEEP_ALIVE_10M\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paused").value(true)).andExpect(jsonPath("$.healthState").value("PAUSED"))
                .andExpect(jsonPath("$.intervalSeconds").value(600)).andExpect(jsonPath("$.headerNamesPreview[0]").value("X-New"));

        getMonitors(owner, "?state=PAUSED&presetMode=KEEP_ALIVE_10M").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        getMonitors(owner, "?state=&presetMode=").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(put("/api/v1/monitors/{id}", id).header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"paused\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.paused").value(false)).andExpect(jsonPath("$.healthState").value("PENDING"));

        getMonitors(other, "/" + id).andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
        mockMvc.perform(delete("/api/v1/monitors/{id}", id).header("Authorization", "Bearer " + other)).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/monitors/{id}", id).header("Authorization", "Bearer " + owner)).andExpect(status().isNoContent());
        getMonitors(owner, "/" + id).andExpect(status().isNotFound());
    }

    @Test
    void cachesSummaryInRedisServesHitsEvictsAndFailsOpen() throws Exception {
        AuthSessionDto owner = register("cache@pulseguard.dev");
        String token = owner.accessToken();
        String cacheKey = "pulseguard:dash:" + owner.user().id();

        postMonitor(token, monitorJson("Cached", CHAOS_URL, "GET", null, "STANDARD", 60, 500, 3000)).andExpect(status().isCreated());
        verify(stringRedisTemplate).delete(cacheKey);

        getMonitors(token, "").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        ArgumentCaptor<String> cachedJson = ArgumentCaptor.forClass(String.class);
        verify(valueOps).set(eq(cacheKey), cachedJson.capture(), eq(Duration.ofSeconds(15)));

        monitorRepository.deleteAll();
        when(valueOps.get(cacheKey)).thenReturn(cachedJson.getValue());
        getMonitors(token, "").andExpect(status().isOk()).andExpect(jsonPath("$[0].name").value("Cached"));

        when(valueOps.get(cacheKey)).thenThrow(new RedisConnectionFailureException("Redis down"));
        doThrow(new RedisConnectionFailureException("Redis down")).when(valueOps).set(anyString(), anyString(), any(Duration.class));
        doThrow(new RedisConnectionFailureException("Redis down")).when(stringRedisTemplate).delete(anyString());
        getMonitors(token, "").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void leasesOnlyDueUnpausedUnleasedMonitorsOrderedByNextCheckAt() {
        UUID userId = register("lease@pulseguard.dev").user().id();
        Instant now = Instant.now();
        MonitorEntity first = saveMonitor(userId, "Due1", false, now.minusSeconds(60), null);
        MonitorEntity expired = saveMonitor(userId, "Due2", false, now.minusSeconds(10), now.minusSeconds(5));
        saveMonitor(userId, "Leased", false, now.minusSeconds(90), now.plusSeconds(30));
        saveMonitor(userId, "Paused", true, now.minusSeconds(90), null);
        saveMonitor(userId, "Future", false, now.plusSeconds(120), null);

        List<MonitorEntity> leased = transactionTemplate.execute(s -> monitorRepository.leaseDueMonitors(now, 10));
        assertThat(leased).extracting(MonitorEntity::getId).containsExactly(first.getId(), expired.getId());
        List<MonitorEntity> one = transactionTemplate.execute(s -> monitorRepository.leaseDueMonitors(now, 1));
        assertThat(one).extracting(MonitorEntity::getId).containsExactly(first.getId());
    }

    private ResultActions postMonitor(String token, String json) throws Exception {
        return mockMvc.perform(post("/api/v1/monitors").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions getMonitors(String token, String suffix) throws Exception {
        return mockMvc.perform(get("/api/v1/monitors" + suffix).header("Authorization", "Bearer " + token));
    }

    private MonitorEntity saveMonitor(UUID userId, String name, boolean paused, Instant nextCheckAt, Instant leaseUntil) {
        MonitorEntity m = new MonitorEntity(
                userId, name, CHAOS_URL, HttpMethod.GET, null, null, List.of(), PresetMode.STANDARD,
                60, 1500, 8000, true, paused ? HealthState.PAUSED : HealthState.PENDING, 0, paused, nextCheckAt, Instant.now());
        m.setLeaseUntil(leaseUntil);
        return monitorRepository.save(m);
    }

    private AuthSessionDto register(String email) {
        return authService.register(new RegisterRequest(email, "StrongPassword123!", "Test Owner"));
    }

    private static String monitorJson(
            String name, String url, String method, String body, String preset, int interval, int degraded, int timeout) {
        String bodyVal = body == null ? "null" : "\"" + body + "\"";
        return """
                {"name":"%s","targetUrl":"%s","httpMethod":"%s","requestBody":%s,
                "presetMode":"%s","intervalSeconds":%d,"degradedLatencyMs":%d,"timeoutMs":%d,"driftDetectionEnabled":true}
                """.formatted(name, url, method, bodyVal, preset, interval, degraded, timeout);
    }
}
