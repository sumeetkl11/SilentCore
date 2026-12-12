package com.pulseguard.ai;

import com.pulseguard.ai.AiDtos.AiExplanationDto;
import com.pulseguard.ai.AiDtos.SimilarIncidentDto;
import com.pulseguard.ai.AiUsageLogEntity.OperationType;
import com.pulseguard.ai.GeminiClientAdapter.EmbeddingResult;
import com.pulseguard.ai.GeminiClientAdapter.GenerationResult;
import com.pulseguard.auth.UserEntity;
import com.pulseguard.auth.UserRepository;
import com.pulseguard.incident.IncidentEntity;
import com.pulseguard.incident.IncidentEntity.IncidentKind;
import com.pulseguard.incident.IncidentEntity.IncidentSeverity;
import com.pulseguard.incident.IncidentEntity.IncidentStatus;
import com.pulseguard.incident.IncidentRepository;
import com.pulseguard.monitor.MonitorEntity;
import com.pulseguard.monitor.MonitorEntity.HttpMethod;
import com.pulseguard.monitor.MonitorEntity.PresetMode;
import com.pulseguard.monitor.MonitorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GeminiGracefulDegradationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private JwtEncoder jwtEncoder;
    @Autowired private UserRepository userRepository;
    @Autowired private MonitorRepository monitorRepository;
    @Autowired private IncidentRepository incidentRepository;
    @Autowired private IncidentMemoryRepository incidentMemoryRepository;
    @Autowired private AiUsageLogRepository aiUsageLogRepository;
    @Autowired private IncidentMemoryService incidentMemoryService;

    @MockitoBean
    private GeminiClientAdapter geminiClientAdapter;

    private UserEntity userA;
    private UserEntity userB;
    private MonitorEntity monitorA;
    private String tokenA;

    @BeforeEach
    void setUp() {
        aiUsageLogRepository.deleteAll();
        incidentMemoryRepository.deleteAll();
        incidentRepository.deleteAll();
        monitorRepository.deleteAll();
        userRepository.deleteAll();

        Instant now = Instant.now();
        userA = userRepository.save(new UserEntity("ai-owner@pulseguard.dev", "hash", "AI Owner", 25, now));
        userB = userRepository.save(new UserEntity("other-owner@pulseguard.dev", "hash", "Other Owner", 25, now));
        monitorA = monitorRepository.save(new MonitorEntity(
                userA.getId(), "Orders API", "https://api.example.com/orders", HttpMethod.GET,
                null, null, List.of(), PresetMode.STANDARD, 60, 1500, 8000, true,
                MonitorEntity.HealthState.UP, 0, false, now, now));
        tokenA = issueAccessToken(userA);
    }

    @Test
    void adapterWithBlankKeyReportsDisabledAndDegradesGracefully() {
        GeminiClientAdapter disabledAdapter = new GeminiClientAdapter("", "gemini-4-hydrogen", "gemini-embedding-001", 768, jsonMapper);
        assertThat(disabledAdapter.isEnabled()).isFalse();
        assertThat(disabledAdapter.embedText("sample resolution")).isEmpty();
    }

    @Test
    void explainReturns503AiDisabledAndMemoryNoOpsWhenKeyUnset() throws Exception {
        when(geminiClientAdapter.isEnabled()).thenReturn(false);
        when(geminiClientAdapter.generateDriftExplanation(anyString()))
                .thenThrow(new com.pulseguard.common.PulseGuardException(
                        com.pulseguard.common.PulseGuardException.ErrorCode.AI_DISABLED,
                        "AI disabled"));

        IncidentEntity incident = createDriftIncident(userA.getId(), monitorA.getId(), "fp-disabled", "$.data.total");

        mockMvc.perform(post("/api/v1/incidents/" + incident.getId() + "/explain")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("AI_DISABLED"));

        incident.resolve("Rolled back deploy", Instant.now());
        incidentRepository.save(incident);
        incidentMemoryService.embedResolvedIncident(incident);
        assertThat(incidentMemoryRepository.count()).isZero();
        assertThat(incidentMemoryService.findSimilarIncidents(userA.getId(), incident)).isEmpty();
    }

    @Test
    void cachesExplanationByDiffFingerprintAndTracksUsageCost() throws Exception {
        when(geminiClientAdapter.isEnabled()).thenReturn(true);
        when(geminiClientAdapter.explainModel()).thenReturn("gemini-4-hydrogen");
        AiExplanationDto dto = new AiExplanationDto(
                "Required field $.data.tracking_id was removed.",
                "Checkout consumers expecting tracking_id will fail.",
                List.of("Check upstream serializer for $.data.tracking_id"),
                List.of("$.data.tracking_id: REQUIRED_FIELD_REMOVED"));
        when(geminiClientAdapter.generateDriftExplanation(anyString()))
                .thenReturn(new GenerationResult(dto, 120, 80, "gemini-4-hydrogen"));

        IncidentEntity first = createDriftIncident(userA.getId(), monitorA.getId(), "fp-shared-123", "$.data.tracking_id");
        IncidentEntity second = createDriftIncident(userA.getId(), monitorA.getId(), "fp-shared-123", "$.data.tracking_id");

        mockMvc.perform(post("/api/v1/incidents/" + first.getId() + "/explain")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary").value(dto.summary()))
                .andExpect(jsonPath("$.evidenceCitations[0]").value("$.data.tracking_id: REQUIRED_FIELD_REMOVED"));

        mockMvc.perform(post("/api/v1/incidents/" + second.getId() + "/explain")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary").value(dto.summary()));

        verify(geminiClientAdapter, times(1)).generateDriftExplanation(anyString());

        mockMvc.perform(get("/api/v1/ai/usage?days=30")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTokens").value(200))
                .andExpect(jsonPath("$.cacheHitRate").value(0.5))
                .andExpect(jsonPath("$.logs.length()").value(2))
                .andExpect(jsonPath("$.logs[0].operationType").value(OperationType.DRIFT_EXPLAIN.name()));
    }

    @Test
    void embedsResolvedIncidentAndRetrievesTenantScopedTop3Similar() {
        when(geminiClientAdapter.isEnabled()).thenReturn(true);
        when(geminiClientAdapter.embeddingModel()).thenReturn("gemini-embedding-001");

        float[] vecMatch = basisVector(0, 1.0f);
        float[] vecPartial = basisVector(0, 0.8f, 1, 0.6f);
        float[] vecOrthogonal = basisVector(2, 1.0f);

        IncidentEntity resolved1 = createResolvedIncident(userA.getId(), monitorA.getId(), "Tracking id missing", "Fixed serializer");
        IncidentEntity resolved2 = createResolvedIncident(userA.getId(), monitorA.getId(), "Order status flipped", "Updated enum");
        IncidentEntity resolvedOtherUser = createResolvedIncident(userB.getId(), monitorA.getId(), "Other tenant leak check", "Secret note");
        IncidentEntity activeTarget = createDriftIncident(userA.getId(), monitorA.getId(), "fp-query", "$.data.tracking_id");

        when(geminiClientAdapter.embedText(anyString()))
                .thenReturn(Optional.of(new EmbeddingResult(vecMatch, 15, "gemini-embedding-001")))
                .thenReturn(Optional.of(new EmbeddingResult(vecPartial, 15, "gemini-embedding-001")))
                .thenReturn(Optional.of(new EmbeddingResult(vecOrthogonal, 15, "gemini-embedding-001")))
                .thenReturn(Optional.of(new EmbeddingResult(vecMatch, 12, "gemini-embedding-001")));

        incidentMemoryService.embedResolvedIncident(resolved1);
        incidentMemoryService.embedResolvedIncident(resolved2);
        incidentMemoryService.embedResolvedIncident(resolvedOtherUser);

        List<SimilarIncidentDto> matches = incidentMemoryService.findSimilarIncidents(userA.getId(), activeTarget);
        assertThat(matches).hasSize(2);
        assertThat(matches.get(0).incidentId()).isEqualTo(resolved1.getId());
        assertThat(matches.get(0).similarityScore()).isGreaterThan(matches.get(1).similarityScore());
        assertThat(matches).noneMatch(m -> m.incidentId().equals(resolvedOtherUser.getId()));
    }

    private IncidentEntity createDriftIncident(UUID userId, UUID monitorId, String fingerprint, String path) {
        JsonNode diff = jsonMapper.readTree("""
                {
                  "diffFingerprint": "%s",
                  "changes": [
                    {
                      "path": "%s",
                      "changeType": "REQUIRED_FIELD_REMOVED",
                      "expectedType": "STRING",
                      "actualType": "MISSING",
                      "severity": "BREAKING"
                    }
                  ]
                }
                """.formatted(fingerprint, path));
        return incidentRepository.save(new IncidentEntity(
                monitorId, userId, IncidentKind.SCHEMA_DRIFT, IncidentSeverity.BREAKING,
                "Schema drift on " + path, diff, null, IncidentStatus.OPEN, null, Instant.now(), null));
    }

    private IncidentEntity createResolvedIncident(UUID userId, UUID monitorId, String summary, String note) {
        return incidentRepository.save(new IncidentEntity(
                monitorId, userId, IncidentKind.SCHEMA_DRIFT, IncidentSeverity.BREAKING,
                summary, null, null, IncidentStatus.RESOLVED, note, Instant.now().minusSeconds(300), Instant.now()));
    }

    private static float[] basisVector(int idx, float val) {
        float[] v = new float[IncidentMemoryEntity.EMBEDDING_DIMENSIONS];
        v[idx] = val;
        return v;
    }

    private static float[] basisVector(int idx1, float val1, int idx2, float val2) {
        float[] v = new float[IncidentMemoryEntity.EMBEDDING_DIMENSIONS];
        v[idx1] = val1;
        v[idx2] = val2;
        return v;
    }

    private String issueAccessToken(UserEntity user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(900))
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
