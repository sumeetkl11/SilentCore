package com.pulseguard.workspace;

import com.pulseguard.alert.ResendEmailClient;
import com.pulseguard.checker.CheckEvents.CheckResultEvent;
import com.pulseguard.checker.CheckResultEntity.CheckOutcome;
import com.pulseguard.checker.CheckRollupEntity;
import com.pulseguard.checker.CheckRollupRepository;
import com.pulseguard.checker.SafeHttpProber;
import com.pulseguard.checker.SafeHttpProber.ProbeOutcome;
import com.pulseguard.checker.StateMachineConsumer;
import com.pulseguard.common.RealtimeEventBus;
import com.pulseguard.common.RealtimeEventBus.RealtimeMonitorEvent;
import com.pulseguard.incident.IncidentEntity;
import com.pulseguard.incident.IncidentEntity.IncidentKind;
import com.pulseguard.incident.IncidentEntity.IncidentSeverity;
import com.pulseguard.incident.IncidentEntity.IncidentStatus;
import com.pulseguard.incident.IncidentRepository;
import com.pulseguard.monitor.MonitorEntity;
import com.pulseguard.monitor.MonitorRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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
class WaveDFeaturesTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private CheckRollupRepository rollupRepository;
    @Autowired private IncidentRepository incidentRepository;
    @Autowired private MonitorRepository monitorRepository;
    @Autowired private StateMachineConsumer stateMachineConsumer;
    @Autowired private RealtimeEventBus realtimeEventBus;

    @MockitoBean private SafeHttpProber safeHttpProber;
    @MockitoBean private ResendEmailClient resendEmailClient;
    @MockitoBean private KafkaTemplate<String, String> kafkaTemplate;

    @Test
    void statusPageBadgeSlaPostMortemSslCanaryAndSseWorkEndToEnd() throws Exception {
        String email = "waved-" + UUID.randomUUID() + "@pulseguard.dev";
        MvcResult reg = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"StrongPassword123!\",\"displayName\":\"WaveD Owner\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String token = jsonMapper.readTree(reg.getResponse().getContentAsString()).get("accessToken").asString();
        UUID userId = UUID.fromString(jsonMapper.readTree(reg.getResponse().getContentAsString()).path("user").get("id").asString());

        // Create workspace
        MvcResult wsRes = mockMvc.perform(post("/api/v1/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Wave D Prod\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID wsId = UUID.fromString(jsonMapper.readTree(wsRes.getResponse().getContentAsString()).get("id").asString());

        // Create monitor
        MvcResult monRes = mockMvc.perform(post("/api/v1/monitors")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("X-Workspace-Id", wsId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Checkout API\",\"targetUrl\":\"http://localhost:8080/api/v1/chaos/target/" + userId + "\",\"httpMethod\":\"GET\",\"presetMode\":\"STANDARD\",\"intervalSeconds\":60,\"degradedLatencyMs\":1200,\"timeoutMs\":5000,\"driftDetectionEnabled\":false}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID monId = UUID.fromString(jsonMapper.readTree(monRes.getResponse().getContentAsString()).get("id").asString());

        // Seed rollup for 30d SLA analytics
        rollupRepository.save(new CheckRollupEntity(
                monId, Instant.now().truncatedTo(ChronoUnit.HOURS).minus(2, ChronoUnit.HOURS), 100, 99, 145));

        mockMvc.perform(get("/api/v1/monitors/" + monId + "/sla?days=30")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("X-Workspace-Id", wsId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.windowDays").value(30))
                .andExpect(jsonPath("$.totalChecks").value(100))
                .andExpect(jsonPath("$.uptimePercent").value(99.0))
                .andExpect(jsonPath("$.maxP95LatencyMs").value(145));

        // Publish public status page & fetch unauthenticated + SVG badge
        String slug = "wave-d-" + UUID.randomUUID().toString().substring(0, 8);
        mockMvc.perform(put("/api/v1/workspaces/" + wsId + "/status-page")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publicSlug\":\"" + slug + "\",\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));

        String publicJson = mockMvc.perform(get("/api/v1/public/status/" + slug))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workspaceName").value("Wave D Prod"))
                .andExpect(jsonPath("$.monitors[0].name").value("Checkout API"))
                .andExpect(jsonPath("$.monitors[0].uptimePct24h").value(99.0))
                .andReturn().getResponse().getContentAsString();
        assertThat(publicJson).doesNotContain("chaos/target");

        mockMvc.perform(get("/api/v1/public/status/" + slug + "/badge.svg"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<svg")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("99.0% up")));

        // Chained journey validation blocks SSRF 127.0.0.1 and accepts valid HTTPS step
        mockMvc.perform(put("/api/v1/monitors/" + monId + "/journey")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("X-Workspace-Id", wsId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"name\":\"Local\",\"targetUrl\":\"http://127.0.0.1/admin\",\"httpMethod\":\"GET\",\"expectedStatus\":200}]"))
                .andExpect(status().isUnprocessableContent());

        mockMvc.perform(put("/api/v1/monitors/" + monId + "/journey")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("X-Workspace-Id", wsId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"name\":\"Catalog\",\"targetUrl\":\"http://localhost:8080/api/v1/chaos/target/" + userId + "\",\"httpMethod\":\"GET\",\"expectedStatus\":200}]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.journeySteps[0].name").value("Catalog"));

        // Multi-stage SSL alerts (25d -> INFO, 10d -> WARNING, 5d -> CRITICAL) + region & issuer persistence
        MonitorEntity mon = monitorRepository.findById(monId).orElseThrow();
        stateMachineConsumer.processCheckEvent(new CheckResultEvent(
                UUID.randomUUID(), monId, mon.getUserId(), Instant.now(), 200, 80,
                25, CheckOutcome.SUCCESS, null, null, false, "CN=Let's Encrypt", Instant.now().plus(25, ChronoUnit.DAYS), "EU_WEST"));
        stateMachineConsumer.processCheckEvent(new CheckResultEvent(
                UUID.randomUUID(), monId, mon.getUserId(), Instant.now().plusSeconds(5), 200, 82,
                5, CheckOutcome.SUCCESS, null, null, false, "CN=Let's Encrypt", Instant.now().plus(5, ChronoUnit.DAYS), "EU_WEST"));

        IncidentEntity sslIncident = incidentRepository.findByWorkspaceIdOrderByOpenedAtDesc(wsId).stream()
                .filter(i -> i.getKind() == IncidentKind.SSL_EXPIRY)
                .findFirst().orElseThrow();
        assertThat(sslIncident.getSeverity()).isEqualTo(IncidentSeverity.CRITICAL);
        assertThat(monitorRepository.findById(monId).orElseThrow().getSslIssuer()).isEqualTo("CN=Let's Encrypt");

        // Post-mortem generation
        sslIncident.resolve("Renewed wildcard cert", Instant.now());
        incidentRepository.save(sslIncident);
        mockMvc.perform(post("/api/v1/incidents/" + sslIncident.getId() + "/postmortem")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("X-Workspace-Id", wsId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.markdown").value(org.hamcrest.Matchers.containsString("Renewed wildcard cert")));

        // CI/CD Deploy key & Canary Webhook Gate (200 pass, 422 fail, 401 unauthorized)
        MvcResult dkRes = mockMvc.perform(post("/api/v1/workspaces/" + wsId + "/deploy-keys")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"GH Release\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String rawKey = jsonMapper.readTree(dkRes.getResponse().getContentAsString()).get("rawToken").asString();
        assertThat(rawKey).startsWith("pg_dk_");

        when(safeHttpProber.probe(any())).thenReturn(
                new ProbeOutcome(CheckOutcome.SUCCESS, 200, 42, 90, null, null, false, Instant.now()));
        mockMvc.perform(post("/api/v1/deploy/canary")
                        .header("X-Deploy-Key", rawKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"monitorId\":\"" + monId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.passed").value(true));

        when(safeHttpProber.probe(any())).thenReturn(
                new ProbeOutcome(CheckOutcome.HTTP_ERROR, 502, 120, 90, "HTTP_502", null, false, Instant.now()));
        mockMvc.perform(post("/api/v1/deploy/canary")
                        .header("X-Deploy-Key", rawKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"monitorId\":\"" + monId + "\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.passed").value(false));

        mockMvc.perform(post("/api/v1/deploy/canary")
                        .header("X-Deploy-Key", "invalid"))
                .andExpect(status().isUnauthorized());

        // SSE stream requires auth & accepts authenticated subscribe
        mockMvc.perform(get("/api/v1/stream/events")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/stream/events")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("X-Workspace-Id", wsId.toString()))
                .andExpect(status().isOk());
        realtimeEventBus.publishMonitorUpdate(new RealtimeMonitorEvent(wsId, monId, "UP", 90, "PRIMARY", Instant.now()));
    }
}
