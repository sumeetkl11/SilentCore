package com.pulseguard.workspace;

import com.pulseguard.alert.AlertChannelEntity;
import com.pulseguard.alert.AlertChannelEntity.ChannelType;
import com.pulseguard.alert.AlertChannelRepository;
import com.pulseguard.alert.AlertDeliveryRepository;
import com.pulseguard.alert.AlertDtos.DispatchResult;
import com.pulseguard.alert.AlertConsumer;
import com.pulseguard.alert.ResendEmailClient;
import com.pulseguard.checker.CheckEvents.StateAlertEvent;
import com.pulseguard.drift.SchemaAstNode;
import com.pulseguard.incident.IncidentEntity;
import com.pulseguard.incident.IncidentEntity.IncidentKind;
import com.pulseguard.incident.IncidentEntity.IncidentSeverity;
import com.pulseguard.incident.IncidentRepository;
import com.pulseguard.incident.IncidentService;
import com.pulseguard.monitor.MonitorEntity.HealthState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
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
class WorkspaceAccessAndGroupTest {

    private static final String SAFE_URL = "http://localhost:8080/api/v1/chaos/target";

    @Autowired private MockMvc mockMvc;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private IncidentService incidentService;
    @Autowired private IncidentRepository incidentRepository;
    @Autowired private AlertChannelRepository channelRepository;
    @Autowired private AlertDeliveryRepository deliveryRepository;
    @Autowired private AlertConsumer alertConsumer;
    @MockitoBean private ResendEmailClient resendEmailClient;

    @BeforeEach
    void setupMocks() {
        deliveryRepository.deleteAll();
        channelRepository.deleteAll();
        when(resendEmailClient.send(anyString(), any())).thenReturn(
                new DispatchResult(com.pulseguard.alert.AlertDeliveryEntity.DeliveryStatus.SENT, "mock-ok"));
    }

    @Test
    void teamWorkspaceSupportsInvitesRbacActivityLogsSharedAlertsAndMonitorGroups() throws Exception {
        String token1 = register("u1-" + UUID.randomUUID() + "@pulseguard.dev", "Sumeet Owner");
        String email2 = "u2-" + UUID.randomUUID() + "@pulseguard.dev";
        String token2 = register(email2, "Teammate Editor");
        String email3 = "u3-" + UUID.randomUUID() + "@pulseguard.dev";
        String token3 = register(email3, "Observer Viewer");
        String token4 = register("u4-" + UUID.randomUUID() + "@pulseguard.dev", "Outsider");

        // Owner creates team workspace
        MvcResult wsRes = mockMvc.perform(post("/api/v1/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Chef Craft Team\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID teamWsId = UUID.fromString(jsonMapper.readTree(wsRes.getResponse().getContentAsString()).get("id").asString());

        // Invite User 2 (EDITOR) & User 3 (VIEWER)
        String inv2Token = invite(token1, teamWsId, email2, "EDITOR");
        String inv3Token = invite(token1, teamWsId, email3, "VIEWER");

        // Outsider cannot hijack User 2's invite
        mockMvc.perform(post("/api/v1/workspaces/invites/accept")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token4)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + inv2Token + "\"}"))
                .andExpect(status().isForbidden());

        // User 2 & User 3 accept
        mockMvc.perform(post("/api/v1/workspaces/invites/accept")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + inv2Token + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("EDITOR"));

        mockMvc.perform(post("/api/v1/workspaces/invites/accept")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token3)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + inv3Token + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("VIEWER"));

        // User 2 (EDITOR) creates a grouped stack inside team workspace
        MvcResult batchRes = mockMvc.perform(post("/api/v1/monitors/batch")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token2)
                        .header("X-Workspace-Id", teamWsId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "stackName":"Chef Craft",
                                  "endpoints":[
                                    {"name":"Chef Craft — Frontend (Vercel)","targetUrl":"%s","httpMethod":"GET","presetMode":"KEEP_ALIVE_10M","intervalSeconds":600,"degradedLatencyMs":1500,"timeoutMs":8000,"driftDetectionEnabled":false},
                                    {"name":"Chef Craft — Backend (Render)","targetUrl":"%s","httpMethod":"GET","presetMode":"KEEP_ALIVE_10M","intervalSeconds":600,"degradedLatencyMs":1500,"timeoutMs":8000,"driftDetectionEnabled":true}
                                  ]
                                }
                                """.formatted(SAFE_URL, SAFE_URL)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.created[0].groupId").isNotEmpty())
                .andReturn();
        UUID monitorId = UUID.fromString(jsonMapper.readTree(batchRes.getResponse().getContentAsString())
                .get("created").get(1).get("id").asString());

        // Monitor groups rollup endpoint shows Chef Craft (2 monitors)
        mockMvc.perform(get("/api/v1/monitor-groups")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token1)
                        .header("X-Workspace-Id", teamWsId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Chef Craft"))
                .andExpect(jsonPath("$[0].totalMonitors").value(2));

        // User 2 updates monitor
        mockMvc.perform(put("/api/v1/monitors/" + monitorId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token2)
                        .header("X-Workspace-Id", teamWsId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"intervalSeconds\":120}"))
                .andExpect(status().isOk());

        // User 3 (VIEWER) can read monitors, but gets 403 on mutations
        mockMvc.perform(get("/api/v1/monitors")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token3)
                        .header("X-Workspace-Id", teamWsId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(delete("/api/v1/monitors/" + monitorId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token3)
                        .header("X-Workspace-Id", teamWsId.toString()))
                .andExpect(status().isForbidden());

        // Outsider (User 4) gets 404 NOT_FOUND on team workspace
        mockMvc.perform(get("/api/v1/monitors")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token4)
                        .header("X-Workspace-Id", teamWsId.toString()))
                .andExpect(status().isNotFound());

        // Promote baseline as User 2 on a drift incident
        IncidentEntity driftInc = incidentService.openOrUpdateActiveIncident(
                monitorId,
                UUID.randomUUID(),
                IncidentKind.SCHEMA_DRIFT,
                IncidentSeverity.BREAKING,
                "Added field",
                jsonMapper.createArrayNode(),
                jsonMapper.valueToTree(SchemaAstNode.object(
                        1, 1.0, false,
                        new java.util.TreeMap<>(java.util.Map.of(
                                "ok",
                                SchemaAstNode.primitive(
                                        java.util.Set.of(SchemaAstNode.PrimitiveType.BOOLEAN), false, 1.0, 1))))));

        mockMvc.perform(post("/api/v1/monitors/" + monitorId + "/baseline/accept")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token2)
                        .header("X-Workspace-Id", teamWsId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"incidentId\":\"" + driftInc.getId() + "\"}"))
                .andExpect(status().isOk());

        // Git-style activity feed shows actions across teammates
        MvcResult actRes = mockMvc.perform(get("/api/v1/workspaces/" + teamWsId + "/activity")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token1))
                .andExpect(status().isOk())
                .andReturn();
        List<String> actionTypes = new java.util.ArrayList<>();
        for (JsonNode n : jsonMapper.readTree(actRes.getResponse().getContentAsString())) {
            actionTypes.add(n.get("actionType").asString());
        }
        assertThat(actionTypes).contains("MEMBER_INVITED", "MEMBER_JOINED", "MONITOR_CREATED", "MONITOR_UPDATED", "BASELINE_PROMOTED");

        // Shared alert delivery: User 1 and User 2 add email alert channels in team workspace -> both receive alert
        mockMvc.perform(post("/api/v1/alert-channels")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token1)
                        .header("X-Workspace-Id", teamWsId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channelType\":\"RESEND_EMAIL\",\"destination\":\"one@pulseguard.dev\",\"cooldownMinutes\":15}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/alert-channels")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token2)
                        .header("X-Workspace-Id", teamWsId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channelType\":\"RESEND_EMAIL\",\"destination\":\"two@pulseguard.dev\",\"cooldownMinutes\":15}"))
                .andExpect(status().isCreated());

        alertConsumer.dispatchStateAlert(new StateAlertEvent(
                UUID.randomUUID(), driftInc.getId(), monitorId, driftInc.getUserId(),
                "Chef Craft — Backend (Render)", "UP->CONFIRMED_DOWN",
                IncidentSeverity.CRITICAL,
                "500 Internal Error", Instant.now()));
        verify(resendEmailClient, times(2)).send(anyString(), any());
    }

    private String register(String email, String displayName) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"StrongPassword123!\",\"displayName\":\"" + displayName + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return jsonMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asString();
    }

    private String invite(String ownerToken, UUID wsId, String email, String role) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces/" + wsId + "/invites")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"role\":\"" + role + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return jsonMapper.readTree(res.getResponse().getContentAsString()).get("inviteToken").asString();
    }
}
