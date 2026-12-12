package com.pulseguard.common;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CommonPrimitivesTest {

    private MockMvc mockMvc;
    private SimpleMeterRegistry meterRegistry;
    private TelemetryMeters telemetryMeters;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new TestAdviceController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        meterRegistry = new SimpleMeterRegistry();
        telemetryMeters = new TelemetryMeters(meterRegistry);
    }

    @Test
    void telemetryMetersRecordsBoundedTagsAndRejectsHighCardinalityKeys() {
        telemetryMeters.recordCheck("SUCCESS", Duration.ofMillis(120));
        telemetryMeters.recordDrift("BREAKING");
        telemetryMeters.recordAlert("RESEND_EMAIL", "SENT");
        telemetryMeters.recordSchedulerLag(1.25);

        assertThat(meterRegistry.get("pulseguard.checks.total").tag("outcome", "SUCCESS").counter().count())
                .isEqualTo(1.0);
        assertThat(meterRegistry.get("pulseguard.drift.total").tag("severity", "BREAKING").counter().count())
                .isEqualTo(1.0);
        assertThat(meterRegistry.get("pulseguard.alerts.total")
                .tag("channel_type", "RESEND_EMAIL")
                .tag("delivery_status", "SENT")
                .counter().count()).isEqualTo(1.0);
        assertThat(meterRegistry.get("pulseguard.scheduler.lag.seconds").gauge().value()).isEqualTo(1.25);

        assertThatThrownBy(() -> telemetryMeters.assertAllowedTags(Map.of("url", "https://example.com")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("url");
        assertThatThrownBy(() -> telemetryMeters.assertAllowedTags(Map.of("monitorId", "abc")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("monitorId");
    }

    @Test
    void securityActorExtractsUserUuidOrThrowsInvalidCredentials() {
        UUID expected = UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("tok")
                .header("alg", "HS256")
                .subject(expected.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();

        assertThat(SecurityActor.currentUserId(jwt)).isEqualTo(expected);
        assertThatThrownBy(() -> SecurityActor.currentUserId(null))
                .isInstanceOf(PulseGuardException.class)
                .extracting(ex -> ((PulseGuardException) ex).getErrorCode())
                .isEqualTo(PulseGuardException.ErrorCode.INVALID_CREDENTIALS);
    }

    @Test
    void globalExceptionHandlerEmitsProblemDetailForDomainAndValidationErrors() throws Exception {
        mockMvc.perform(get("/test/ssrf"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("SSRF_BLOCKED"))
                .andExpect(jsonPath("$.detail").value("Loopback address blocked"));

        mockMvc.perform(get("/test/ai-disabled"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("AI_DISABLED"));

        mockMvc.perform(get("/test/forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.instance").value("/test/validate"));

        mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad-json"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"));

        mockMvc.perform(get("/test/conflict"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("CONFLICT"));
    }

    @RestController
    static class TestAdviceController {
        @GetMapping("/test/ssrf")
        void ssrf() {
            throw new PulseGuardException(PulseGuardException.ErrorCode.SSRF_BLOCKED, "Loopback address blocked");
        }

        @GetMapping("/test/ai-disabled")
        void aiDisabled() {
            throw new PulseGuardException(PulseGuardException.ErrorCode.AI_DISABLED, "Missing GOOGLE_API_KEY");
        }

        @GetMapping("/test/forbidden")
        void forbidden() {
            throw new AccessDeniedException("Forbidden");
        }

        @GetMapping("/test/conflict")
        void conflict() {
            throw new org.springframework.dao.DataIntegrityViolationException("duplicate key");
        }

        @PostMapping("/test/validate")
        void validate(@Valid @RequestBody ValidationPayload payload) {
        }
    }

    record ValidationPayload(@NotBlank @Email String email) {
    }
}
