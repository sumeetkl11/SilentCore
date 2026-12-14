package com.pulseguard.alert;

import com.pulseguard.alert.AlertChannelEntity.ChannelType;
import com.pulseguard.alert.AlertDeliveryEntity.DeliveryStatus;
import com.pulseguard.alert.AlertDtos.AlertPayload;
import com.pulseguard.auth.AuthDtos.RegisterRequest;
import com.pulseguard.auth.*;
import com.pulseguard.checker.CheckEvents.*;
import com.pulseguard.drift.SchemaDriftClassifier.*;
import com.pulseguard.incident.*;
import com.pulseguard.incident.IncidentEntity.*;
import com.pulseguard.monitor.*;
import com.pulseguard.monitor.MonitorEntity.*;
import com.resend.Resend;
import com.resend.core.exception.ResendException;
import com.resend.services.emails.Emails;
import com.resend.services.emails.model.*;
import io.github.resilience4j.circuitbreaker.*;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.*;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.*;
import org.springframework.web.client.*;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.time.*;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "pulseguard.resend.api-key=re_test_dummy_key",
        "pulseguard.resend.from-email=alerts@pulseguard.dev",
        "pulseguard.app.base-url=https://status.custom-domain.example/",
        "pulseguard.jwt.secret=aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
})
class AlertCooldownAndCircuitTest {

    private static final String SAFE_WEBHOOK = "https://93.184.216.34/webhook";

    @Autowired private MockMvc mockMvc;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private AuthService authService;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshSessionRepository refreshSessionRepository;
    @Autowired private MonitorRepository monitorRepository;
    @Autowired private IncidentRepository incidentRepository;
    @Autowired private AlertChannelRepository channelRepository;
    @Autowired private AlertDeliveryRepository deliveryRepository;
    @Autowired private CooldownService cooldownService;
    @Autowired private ResendEmailClient resendEmailClient;
    @Autowired private WebhookAlertClient webhookAlertClient;
    @Autowired private AlertConsumer alertConsumer;
    @Autowired private CircuitBreakerRegistry circuitBreakerRegistry;
    @Autowired private MeterRegistry meterRegistry;

    @MockitoBean private StringRedisTemplate stringRedisTemplate;
    @MockitoBean private Resend resend;
    @MockitoBean private RestClient webhookRestClient;

    private ValueOperations<String, String> valueOps;
    private Emails mockEmails;
    private RestClient.ResponseSpec responseSpec;
    private UUID userId;
    private String token;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        deliveryRepository.deleteAll();
        channelRepository.deleteAll();
        incidentRepository.deleteAll();
        monitorRepository.deleteAll();
        refreshSessionRepository.deleteAll();
        userRepository.deleteAll();
        circuitBreakerRegistry.circuitBreaker("resendAlert").reset();
        circuitBreakerRegistry.circuitBreaker("webhookAlert").reset();

        valueOps = mock(ValueOperations.class);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOps);
        mockEmails = mock(Emails.class);
        when(resend.emails()).thenReturn(mockEmails);

        var bodyUri = mock(RestClient.RequestBodyUriSpec.class);
        var bodySpec = mock(RestClient.RequestBodySpec.class);
        responseSpec = mock(RestClient.ResponseSpec.class);
        when(webhookRestClient.post()).thenReturn(bodyUri);
        when(bodyUri.uri(any(URI.class))).thenReturn(bodySpec);
        when(bodySpec.contentType(MediaType.APPLICATION_JSON)).thenReturn(bodySpec);
        when(bodySpec.body(any(Object.class))).thenReturn(bodySpec);
        when(bodySpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.toBodilessEntity()).thenReturn(ResponseEntity.ok().build());

        var session = authService.register(new RegisterRequest("alert@pulseguard.dev", "StrongPassword123!", "Alert Owner"));
        userId = session.user().id();
        token = session.accessToken();
    }

    @Test
    void crudValidatesChannelsEnforcesTenantIsolationAndRunsTestEndpoint() throws Exception {
        postChannel(token, "RESEND_EMAIL", "not-an-email", 15).andExpect(status().isBadRequest());
        postChannel(token, "WEBHOOK", "https://169.254.169.254/hook", 15)
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.errorCode").value("SSRF_BLOCKED"));
        postChannel(token, "WEBHOOK", "http://93.184.216.34/hook", 15)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"));
        postChannel(token, "RESEND_EMAIL", "owner@pulseguard.dev", 4).andExpect(status().isBadRequest());

        when(mockEmails.send(any(CreateEmailOptions.class))).thenReturn(new CreateEmailResponse("em_123"));
        MvcResult created = postChannel(token, "RESEND_EMAIL", "owner@pulseguard.dev", 20)
                .andExpect(status().isCreated()).andExpect(jsonPath("$.cooldownMinutes").value(20)).andReturn();
        String id = jsonMapper.readTree(created.getResponse().getContentAsString()).get("id").asString();

        mockMvc.perform(get("/api/v1/alert-channels").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(post("/api/v1/alert-channels/{id}/test", id).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.deliveryStatus").value("SENT"));

        String other = authService.register(new RegisterRequest("other@pulseguard.dev", "StrongPassword123!", "Other")).accessToken();
        mockMvc.perform(delete("/api/v1/alert-channels/{id}", id).header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/alert-channels/{id}", id).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    @Test
    void enforcesRedisCooldownFailOpenAndDispatchesKafkaStateAndDriftAlerts() throws Exception {
        MonitorEntity monitor = monitorRepository.save(new MonitorEntity(
                userId, "Billing API", "https://93.184.216.34/health", HttpMethod.GET, null, null,
                List.of(), PresetMode.STANDARD, 60, 1500, 8000, true, HealthState.CONFIRMED_DOWN, 3, false,
                Instant.now(), Instant.now()));
        IncidentEntity incident = incidentRepository.save(new IncidentEntity(
                monitor.getId(), userId, IncidentKind.DOWNTIME, IncidentSeverity.CRITICAL,
                "3 consecutive failures", null, null, IncidentStatus.OPEN, null, Instant.now(), null));

        channelRepository.save(new AlertChannelEntity(userId, ChannelType.RESEND_EMAIL, "oncall@pulseguard.dev", 15, true, Instant.now()));
        channelRepository.save(new AlertChannelEntity(userId, ChannelType.WEBHOOK, SAFE_WEBHOOK, 15, true, Instant.now()));
        channelRepository.save(new AlertChannelEntity(userId, ChannelType.WEBHOOK, "https://93.184.216.34/disabled", 15, false, Instant.now()));

        when(mockEmails.send(any(CreateEmailOptions.class))).thenReturn(new CreateEmailResponse("em_alert"));
        String expectedKey = "pulseguard:cooldown:" + monitor.getId() + ":CONFIRMED_DOWN";
        when(valueOps.setIfAbsent(expectedKey, "1", Duration.ofMinutes(15))).thenReturn(true, false);

        StateAlertEvent alertEvent = new StateAlertEvent(
                UUID.randomUUID(), incident.getId(), monitor.getId(), userId, "Billing API",
                "CONFIRMED_DOWN", IncidentSeverity.CRITICAL, "3 consecutive HTTP 500", Instant.now());
        alertConsumer.onStateAlert(jsonMapper.writeValueAsString(alertEvent));
        alertConsumer.onStateAlert(jsonMapper.writeValueAsString(alertEvent));

        org.mockito.ArgumentCaptor<CreateEmailOptions> emailCaptor = org.mockito.ArgumentCaptor.forClass(CreateEmailOptions.class);
        verify(mockEmails, times(1)).send(emailCaptor.capture());
        CreateEmailOptions sentEmail = emailCaptor.getValue();
        assertThat(sentEmail.getHtml()).contains("https://status.custom-domain.example/incidents/" + incident.getId());
        assertThat(sentEmail.getHtml()).doesNotContain("https://app.pulseguard.dev");
        assertThat(sentEmail.getHeaders()).containsEntry("List-Unsubscribe", "<https://status.custom-domain.example/alerts>");
        verify(webhookRestClient, times(1)).post();
        assertThat(deliveryRepository.findByIncidentIdOrderByAttemptedAtDesc(incident.getId()))
                .extracting(AlertDeliveryEntity::getDeliveryStatus)
                .containsExactlyInAnyOrder(DeliveryStatus.SENT, DeliveryStatus.SENT,
                        DeliveryStatus.SUPPRESSED_COOLDOWN, DeliveryStatus.SUPPRESSED_COOLDOWN);

        when(valueOps.setIfAbsent(eq("pulseguard:cooldown:" + monitor.getId() + ":SCHEMA_DRIFT"), eq("1"), any(Duration.class)))
                .thenThrow(new RedisConnectionFailureException("Upstash unreachable"));
        assertThat(cooldownService.tryAcquire(monitor.getId(), "SCHEMA_DRIFT", 900)).isTrue();

        DriftEvent driftEvent = new DriftEvent(
                UUID.randomUUID(), incident.getId(), monitor.getId(), userId, "Billing API",
                DriftSeverity.BREAKING, "a".repeat(64),
                List.of(new StructuralDiffItem("$.id", "REQUIRED_FIELD_REMOVED", "STRING", "MISSING", DriftSeverity.BREAKING)),
                Instant.now());
        alertConsumer.onDriftEvent(jsonMapper.writeValueAsString(driftEvent));
        verify(mockEmails, times(2)).send(any(CreateEmailOptions.class));
        double suppressed = meterRegistry.find("pulseguard.alerts.total").tag("delivery_status", "SUPPRESSED_COOLDOWN")
                .counters().stream().mapToDouble(Counter::count).sum();
        assertThat(suppressed).isEqualTo(2.0);
    }

    @Test
    void circuitBreakerTripsToOpenForResendAndWebhookAndHandlesBlankApiKeyAndSsrf() throws Exception {
        ResendEmailClient unconfigured = new ResendEmailClient("", "onboarding@resend.dev", null);
        AlertPayload payload = new AlertPayload(
                UUID.randomUUID(), UUID.randomUUID(), userId, "Checkout API", "CONFIRMED_DOWN",
                "CRITICAL", "Service down", Instant.now());
        assertThat(unconfigured.send("dev@pulseguard.dev", payload).status()).isEqualTo(DeliveryStatus.FAILED);

        when(mockEmails.send(any(CreateEmailOptions.class))).thenThrow(new ResendException("Resend 503"));
        for (int i = 0; i < 5; i++) {
            assertThat(resendEmailClient.send("dev@pulseguard.dev", payload).status()).isEqualTo(DeliveryStatus.FAILED);
        }
        assertThat(circuitBreakerRegistry.circuitBreaker("resendAlert").getState()).isEqualTo(CircuitBreaker.State.OPEN);
        assertThat(resendEmailClient.send("dev@pulseguard.dev", payload).status()).isEqualTo(DeliveryStatus.CIRCUIT_OPEN);

        when(responseSpec.toBodilessEntity()).thenThrow(new RestClientException("Webhook 502"));
        for (int i = 0; i < 5; i++) {
            assertThat(webhookAlertClient.send(SAFE_WEBHOOK, payload).status()).isEqualTo(DeliveryStatus.FAILED);
        }
        assertThat(circuitBreakerRegistry.circuitBreaker("webhookAlert").getState()).isEqualTo(CircuitBreaker.State.OPEN);
        assertThat(webhookAlertClient.send(SAFE_WEBHOOK, payload).status()).isEqualTo(DeliveryStatus.CIRCUIT_OPEN);

        circuitBreakerRegistry.circuitBreaker("webhookAlert").reset();
        assertThat(webhookAlertClient.send("https://169.254.169.254/steal", payload).status()).isEqualTo(DeliveryStatus.FAILED);
    }

    private ResultActions postChannel(String authToken, String type, String destination, int cooldown) throws Exception {
        return mockMvc.perform(post("/api/v1/alert-channels").header("Authorization", "Bearer " + authToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"channelType\":\"%s\",\"destination\":\"%s\",\"cooldownMinutes\":%d}"
                        .formatted(type, destination, cooldown)));
    }
}
