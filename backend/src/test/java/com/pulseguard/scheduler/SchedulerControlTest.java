package com.pulseguard.scheduler;

import com.pulseguard.auth.AuthDtos.RegisterRequest;
import com.pulseguard.auth.AuthService;
import com.pulseguard.auth.RefreshSessionRepository;
import com.pulseguard.auth.UserRepository;
import com.pulseguard.checker.CheckResultEntity.CheckOutcome;
import com.pulseguard.checker.CheckResultRepository;
import com.pulseguard.checker.LeaseWorker;
import com.pulseguard.checker.SafeHttpProber;
import com.pulseguard.checker.SafeHttpProber.ProbeOutcome;
import com.pulseguard.monitor.MonitorEntity;
import com.pulseguard.monitor.MonitorEntity.HealthState;
import com.pulseguard.monitor.MonitorEntity.HttpMethod;
import com.pulseguard.monitor.MonitorEntity.PresetMode;
import com.pulseguard.monitor.MonitorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SchedulerControlTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private AuthService authService;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshSessionRepository refreshSessionRepository;
    @Autowired private MonitorRepository monitorRepository;
    @Autowired private CheckResultRepository checkResultRepository;
    @Autowired private SchedulerSettingRepository schedulerSettingRepository;
    @Autowired private SchedulerControlService schedulerControlService;
    @Autowired private LeaseWorker leaseWorker;

    @MockitoBean private SafeHttpProber safeHttpProber;
    @MockitoBean private StringRedisTemplate stringRedisTemplate;
    @MockitoBean private KafkaTemplate<String, String> kafkaTemplate;

    private UUID userId;
    private String token;
    private String otherToken;

    @BeforeEach
    void setUp() {
        checkResultRepository.deleteAll();
        monitorRepository.deleteAll();
        schedulerSettingRepository.deleteAll();
        refreshSessionRepository.deleteAll();
        userRepository.deleteAll();

        var owner = authService.register(new RegisterRequest(
                "sched@pulseguard.dev", "StrongPassword123!", "Scheduler Owner"));
        userId = owner.user().id();
        token = owner.accessToken();
        otherToken = authService.register(new RegisterRequest(
                "other@pulseguard.dev", "StrongPassword123!", "Other Owner")).accessToken();

        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));
        when(safeHttpProber.probe(any())).thenReturn(
                new ProbeOutcome(CheckOutcome.SUCCESS, 200, 42, 60, null, null, false, Instant.now()));
    }

    @Test
    void enforcesAuthAndValidatesRequestPayload() throws Exception {
        mockMvc.perform(get("/api/v1/scheduler/status"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));

        mockMvc.perform(put("/api/v1/scheduler/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"schedulerEnabled\":false}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(put("/api/v1/scheduler/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"schedulerEnabled\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"));
    }

    @Test
    void defaultsEnabledCountsUnpausedMonitorsAndTogglesPerUser() throws Exception {
        saveMonitor(userId, false, Instant.now().plusSeconds(60));
        saveMonitor(userId, false, Instant.now().plusSeconds(60));
        saveMonitor(userId, true, Instant.now().plusSeconds(60));

        assertThat(schedulerControlService.isSchedulerEnabled(userId)).isTrue();

        mockMvc.perform(get("/api/v1/scheduler/status").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schedulerEnabled").value(true))
                .andExpect(jsonPath("$.activeMonitors").value(2))
                .andExpect(jsonPath("$.updatedAt").isNotEmpty());

        MvcResult pausedRes = mockMvc.perform(put("/api/v1/scheduler/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"schedulerEnabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schedulerEnabled").value(false))
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andReturn();

        Instant pausedAt = Instant.parse(jsonMapper.readTree(pausedRes.getResponse().getContentAsString())
                .get("updatedAt").asString());

        assertThat(schedulerControlService.isSchedulerEnabled(userId)).isFalse();
        mockMvc.perform(get("/api/v1/scheduler/status").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schedulerEnabled").value(false))
                .andExpect(jsonPath("$.activeMonitors").value(2));

        // Other user remains unaffected (tenant isolation).
        mockMvc.perform(get("/api/v1/scheduler/status").header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schedulerEnabled").value(true))
                .andExpect(jsonPath("$.activeMonitors").value(0));

        MvcResult resumedRes = mockMvc.perform(put("/api/v1/scheduler/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"schedulerEnabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schedulerEnabled").value(true))
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andReturn();

        Instant resumedAt = Instant.parse(jsonMapper.readTree(resumedRes.getResponse().getContentAsString())
                .get("updatedAt").asString());
        assertThat(resumedAt).isAfterOrEqualTo(pausedAt);
        assertThat(schedulerSettingRepository.count()).isEqualTo(1);
    }

    @Test
    void pausesLeaseWorkerPeriodicPollingWhileCheckNowStillExecutes() throws Exception {
        MonitorEntity dueMonitor = saveMonitor(userId, false, Instant.now().minusSeconds(10));

        mockMvc.perform(put("/api/v1/scheduler/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"schedulerEnabled\":false}"))
                .andExpect(status().isOk());

        assertThat(leaseWorker.pollDueMonitorsOnce()).isZero();
        verify(safeHttpProber, never()).probe(any());
        assertThat(monitorRepository.findById(dueMonitor.getId()).orElseThrow().getLeaseUntil()).isNull();

        // Manual checkNow bypasses global scheduler pause.
        assertThat(leaseWorker.checkNow(userId, dueMonitor.getId()).healthState()).isEqualTo(HealthState.UP);
        verify(safeHttpProber).probe(any());

        // Resuming allows periodic leasing to pick up due monitors again.
        mockMvc.perform(put("/api/v1/scheduler/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"schedulerEnabled\":true}"))
                .andExpect(status().isOk());

        MonitorEntity dueAgain = saveMonitor(userId, false, Instant.now().minusSeconds(5));
        assertThat(leaseWorker.pollDueMonitorsOnce()).isEqualTo(1);
        assertThat(monitorRepository.findById(dueAgain.getId()).orElseThrow().getLeaseUntil()).isAfter(Instant.now());
    }

    @Test
    void teamWorkspacePauseIsIsolatedFromPersonalWorkspaceInLeaseWorker() throws Exception {
        MvcResult wsRes = mockMvc.perform(post("/api/v1/workspaces")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Core Team\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID teamWsId = UUID.fromString(jsonMapper.readTree(wsRes.getResponse().getContentAsString()).get("id").asString());

        MonitorEntity personalMon = saveMonitor(userId, false, Instant.now().minusSeconds(10));
        MonitorEntity teamMon = saveMonitor(userId, false, Instant.now().minusSeconds(10));
        teamMon.setWorkspaceId(teamWsId);
        monitorRepository.save(teamMon);

        // Pause ONLY team workspace: team monitor skipped, personal monitor still leased.
        mockMvc.perform(put("/api/v1/scheduler/status")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Workspace-Id", teamWsId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"schedulerEnabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schedulerEnabled").value(false));

        assertThat(schedulerControlService.isSchedulerEnabled(teamWsId, userId)).isFalse();
        assertThat(schedulerControlService.isSchedulerEnabled(null, userId)).isTrue();
        assertThat(leaseWorker.pollDueMonitorsOnce()).isEqualTo(1);
        assertThat(monitorRepository.findById(personalMon.getId()).orElseThrow().getLeaseUntil()).isAfter(Instant.now());
        assertThat(monitorRepository.findById(teamMon.getId()).orElseThrow().getLeaseUntil()).isNull();

        // Resume team workspace & pause personal workspace: team monitor leased, new personal monitor skipped.
        mockMvc.perform(put("/api/v1/scheduler/status")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Workspace-Id", teamWsId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"schedulerEnabled\":true}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/scheduler/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"schedulerEnabled\":false}"))
                .andExpect(status().isOk());

        MonitorEntity personalMon2 = saveMonitor(userId, false, Instant.now().minusSeconds(5));
        assertThat(leaseWorker.pollDueMonitorsOnce()).isEqualTo(1);
        assertThat(monitorRepository.findById(teamMon.getId()).orElseThrow().getLeaseUntil()).isAfter(Instant.now());
        assertThat(monitorRepository.findById(personalMon2.getId()).orElseThrow().getLeaseUntil()).isNull();
    }

    private MonitorEntity saveMonitor(UUID ownerId, boolean paused, Instant nextCheckAt) {
        return monitorRepository.save(new MonitorEntity(
                ownerId, "Side Project API", "https://api.example.com/health", HttpMethod.GET,
                null, null, List.of(), PresetMode.STANDARD, 60, 1500, 8000, true,
                paused ? HealthState.PAUSED : HealthState.PENDING, 0, paused, nextCheckAt, Instant.now()));
    }
}
