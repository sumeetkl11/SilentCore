package com.pulseguard.monitor;

import com.pulseguard.auth.AuthDtos.AuthSessionDto;
import com.pulseguard.auth.AuthDtos.LoginRequest;
import com.pulseguard.auth.AuthDtos.RegisterRequest;
import com.pulseguard.auth.AuthService;
import com.pulseguard.auth.RefreshSessionRepository;
import com.pulseguard.auth.UserEntity;
import com.pulseguard.auth.UserRepository;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.monitor.MonitorDtos.BatchCreateMonitorsRequest;
import com.pulseguard.monitor.MonitorDtos.BatchCreateMonitorsResponse;
import com.pulseguard.monitor.MonitorDtos.CreateMonitorRequest;
import com.pulseguard.monitor.MonitorEntity.HttpMethod;
import com.pulseguard.monitor.MonitorEntity.PresetMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MonitorBatchServiceTest {

    private static final String SAFE_URL = "http://localhost:8080/api/v1/chaos/target";
    private static final String BLOCKED_SSRF_URL = "http://127.0.0.1";

    @Autowired private MockMvc mockMvc;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private AuthService authService;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshSessionRepository refreshSessionRepository;
    @Autowired private MonitorRepository monitorRepository;
    @Autowired private MonitorService monitorService;
    @Autowired private MonitorBatchService monitorBatchService;
    @Autowired private PasswordEncoder passwordEncoder;

    @MockitoBean private StringRedisTemplate stringRedisTemplate;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        monitorRepository.deleteAll();
        refreshSessionRepository.deleteAll();
        userRepository.deleteAll();
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOps);
    }

    @Test
    void createsTwoEndpointStackPersistsBothAndMasksHeaders() throws Exception {
        AuthSessionDto session = register("stack@pulseguard.dev");
        CreateMonitorRequest frontend = endpoint("Chef Craft - Frontend (Vercel)", SAFE_URL, PresetMode.KEEP_ALIVE_10M, false);
        CreateMonitorRequest backend = new CreateMonitorRequest(
                "Chef Craft - Backend (Render)", SAFE_URL, HttpMethod.GET, null,
                Map.of("Authorization", "Bearer secret-batch-key"), PresetMode.KEEP_ALIVE_10M, 60, 1500, 8000, true);
        BatchCreateMonitorsRequest request = new BatchCreateMonitorsRequest("Chef Craft", List.of(frontend, backend));

        MvcResult result = postBatch(session.accessToken(), request)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.created.length()").value(2))
                .andExpect(jsonPath("$.created[0].name").value("Chef Craft - Frontend (Vercel)"))
                .andExpect(jsonPath("$.created[0].driftDetectionEnabled").value(false))
                .andExpect(jsonPath("$.created[0].intervalSeconds").value(600))
                .andExpect(jsonPath("$.created[1].name").value("Chef Craft - Backend (Render)"))
                .andExpect(jsonPath("$.created[1].driftDetectionEnabled").value(true))
                .andExpect(jsonPath("$.created[1].intervalSeconds").value(600))
                .andExpect(jsonPath("$.created[1].headerNamesPreview[0]").value("Authorization"))
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain("secret-batch-key");
        assertThat(monitorRepository.countByUserId(session.user().id())).isEqualTo(2L);
    }

    @Test
    void rejectsBatchExceedingQuotaWithZeroNewInsertsAndSerializesConcurrentBatches() throws Exception {
        UserEntity limited = userRepository.save(new UserEntity(
                "quota-batch@pulseguard.dev", passwordEncoder.encode("StrongPassword123!"), "Quota User", 2, Instant.now()));
        String token = authService.login(new LoginRequest(limited.getEmail(), "StrongPassword123!")).accessToken();

        monitorService.create(limited.getId(), endpoint("Existing API", SAFE_URL, PresetMode.STANDARD, true));
        BatchCreateMonitorsRequest batch = new BatchCreateMonitorsRequest("Overflow Stack", List.of(
                endpoint("Frontend", SAFE_URL, PresetMode.KEEP_ALIVE_10M, false),
                endpoint("Backend", SAFE_URL, PresetMode.KEEP_ALIVE_10M, true)));

        postBatch(token, batch)
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.errorCode").value("QUOTA_EXCEEDED"));
        assertThat(monitorRepository.countByUserId(limited.getId())).isEqualTo(1L);
        assertErrorCode(() -> monitorBatchService.createBatch(limited.getId(), batch), ErrorCode.QUOTA_EXCEEDED);
        assertThat(monitorRepository.countByUserId(limited.getId())).isEqualTo(1L);

        postBatch(token, new BatchCreateMonitorsRequest("Fits Quota", List.of(endpoint("Exact", SAFE_URL, PresetMode.STANDARD, true))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.created.length()").value(1));
        assertThat(monitorRepository.countByUserId(limited.getId())).isEqualTo(2L);

        UserEntity racer = userRepository.save(new UserEntity(
                "concurrent-quota@pulseguard.dev", passwordEncoder.encode("StrongPassword123!"), "Racer", 4, Instant.now()));
        CountDownLatch ready = new CountDownLatch(4);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Future<String>> futures = IntStream.range(0, 4).mapToObj(i -> pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                try {
                    BatchCreateMonitorsResponse res = monitorBatchService.createBatch(racer.getId(), new BatchCreateMonitorsRequest(
                            "Race " + i, List.of(endpoint("FE " + i, SAFE_URL, PresetMode.STANDARD, false), endpoint("BE " + i, SAFE_URL, PresetMode.STANDARD, true))));
                    return "CREATED:" + res.created().size();
                } catch (PulseGuardException ex) {
                    return ex.getErrorCode().name();
                }
            })).toList();
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<String> outcomes = new ArrayList<>();
            for (Future<String> future : futures) {
                outcomes.add(future.get(15, TimeUnit.SECONDS));
            }
            assertThat(outcomes.stream().filter("CREATED:2"::equals).count()).isEqualTo(2L);
            assertThat(outcomes.stream().filter("QUOTA_EXCEEDED"::equals).count()).isEqualTo(2L);
            assertThat(monitorRepository.countByUserId(racer.getId())).isEqualTo(4L);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void rollsBackFirstEndpointWhenSecondEndpointFailsSsrfOrDomainValidation() throws Exception {
        AuthSessionDto session = register("ssrf-rollback@pulseguard.dev");
        UUID userId = session.user().id();
        BatchCreateMonitorsRequest ssrfReq = new BatchCreateMonitorsRequest("Unsafe Stack", List.of(
                endpoint("Valid Frontend", SAFE_URL, PresetMode.STANDARD, false),
                endpoint("Blocked Loopback", BLOCKED_SSRF_URL, PresetMode.STANDARD, true)));

        postBatch(session.accessToken(), ssrfReq)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errorCode").value("SSRF_BLOCKED"))
                .andExpect(jsonPath("$.fieldErrors['endpoints[1].targetUrl']").exists());
        assertThat(monitorRepository.countByUserId(userId)).isZero();

        assertErrorCode(() -> monitorBatchService.createBatch(userId, ssrfReq), ErrorCode.SSRF_BLOCKED);
        assertThat(monitorRepository.countByUserId(userId)).isZero();

        CreateMonitorRequest badLatency = new CreateMonitorRequest(
                "Bad Latency", SAFE_URL, HttpMethod.GET, null, Map.of(), PresetMode.STANDARD, 60, 5000, 3000, true);
        BatchCreateMonitorsRequest domainErrReq = new BatchCreateMonitorsRequest(
                "Invalid Stack", List.of(endpoint("Valid First", SAFE_URL, PresetMode.STANDARD, false), badLatency));
        postBatch(session.accessToken(), domainErrReq)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors['endpoints[1].degradedLatencyMs']").exists());
        assertThat(monitorRepository.countByUserId(userId)).isZero();
    }

    @Test
    void rejectsInvalidBatchPayloadsAndUnauthenticatedRequests() throws Exception {
        AuthSessionDto session = register("validation@pulseguard.dev");
        String token = session.accessToken();
        List<CreateMonitorRequest> six = IntStream.rangeClosed(1, 6)
                .mapToObj(i -> endpoint("Service " + i, SAFE_URL, PresetMode.STANDARD, true)).toList();

        postBatch(token, new BatchCreateMonitorsRequest("Too Big", six))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"));
        postBatch(token, new BatchCreateMonitorsRequest("Empty", List.of()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"));
        postBatch(token, new BatchCreateMonitorsRequest("x".repeat(81), six.subList(0, 1)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"));
        postBatch(token, new BatchCreateMonitorsRequest("Short Name", List.of(
                six.get(0), endpoint("x", SAFE_URL, PresetMode.STANDARD, true))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors['endpoints[1].name']").exists());
        postBatchRaw(token, "{\"stackName\":\"Null Item\",\"endpoints\":[null]}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"));
        postBatchRaw(token, "{}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"));
        mockMvc.perform(post("/api/v1/monitors/batch").contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(new BatchCreateMonitorsRequest("No Auth", six.subList(0, 1)))))
                .andExpect(status().isUnauthorized());

        assertErrorCode(() -> monitorBatchService.createBatch(
                session.user().id(), new BatchCreateMonitorsRequest("x".repeat(81), six.subList(0, 1))), ErrorCode.VALIDATION_FAILED);
        assertErrorCode(() -> monitorBatchService.createBatch(
                null, new BatchCreateMonitorsRequest("Ok", six.subList(0, 1))), ErrorCode.NOT_FOUND);
        assertThat(monitorRepository.countByUserId(session.user().id())).isZero();

        postBatch(token, new BatchCreateMonitorsRequest("Max Five", six.subList(0, 5)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.created.length()").value(5));
        assertThat(monitorRepository.countByUserId(session.user().id())).isEqualTo(5L);
    }

    private ResultActions postBatch(String token, BatchCreateMonitorsRequest request) throws Exception {
        return postBatchRaw(token, jsonMapper.writeValueAsString(request));
    }

    private ResultActions postBatchRaw(String token, String json) throws Exception {
        return mockMvc.perform(post("/api/v1/monitors/batch")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private static void assertErrorCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call).isInstanceOf(PulseGuardException.class)
                .extracting(ex -> ((PulseGuardException) ex).getErrorCode()).isEqualTo(expected);
    }

    private AuthSessionDto register(String email) {
        return authService.register(new RegisterRequest(email, "StrongPassword123!", "Batch Owner"));
    }

    private static CreateMonitorRequest endpoint(String name, String url, PresetMode preset, boolean driftDetectionEnabled) {
        return new CreateMonitorRequest(name, url, HttpMethod.GET, null, Map.of(), preset, 60, 1500, 8000, driftDetectionEnabled);
    }
}
