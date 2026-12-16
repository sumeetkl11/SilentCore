package com.pulseguard.alert;

import com.pulseguard.alert.AlertDtos.AlertPayload;
import com.pulseguard.alert.AlertDtos.DispatchResult;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.common.PulseGuardException.ValidationException;
import com.resend.Resend;
import com.resend.core.exception.ResendException;
import com.resend.services.emails.model.CreateEmailOptions;
import com.resend.services.emails.model.CreateEmailResponse;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class ResendEmailClient {

    private final Resend resend;
    private final String fromEmail;
    private final String appBaseUrl;
    private final EmailTemplateRenderer templateRenderer;

    @Autowired
    public ResendEmailClient(
            @Value("${pulseguard.resend.api-key:}") String apiKey,
            @Value("${pulseguard.resend.from-email:onboarding@resend.dev}") String fromEmail,
            @Value("${pulseguard.app.base-url:http://localhost:5173}") String appBaseUrl,
            ObjectProvider<Resend> resendProvider,
            EmailTemplateRenderer templateRenderer) {
        this.fromEmail = (fromEmail == null || fromEmail.isBlank()) ? "onboarding@resend.dev" : fromEmail.trim();
        this.appBaseUrl = normalizeBaseUrl(appBaseUrl);
        this.templateRenderer = templateRenderer;
        Resend provided = resendProvider != null ? resendProvider.getIfAvailable() : null;
        if (provided != null) {
            this.resend = provided;
        } else if (apiKey != null && !apiKey.isBlank()) {
            this.resend = Resend.builder()
                    .apiKey(apiKey.trim())
                    .connectTimeout(Duration.ofSeconds(5))
                    .readTimeout(Duration.ofSeconds(15))
                    .build();
        } else {
            this.resend = null;
        }
    }

    // Backward-compatible constructor for tests
    public ResendEmailClient(String apiKey, String fromEmail, ObjectProvider<Resend> resendProvider) {
        this(apiKey, fromEmail, "http://localhost:5173", resendProvider, new EmailTemplateRenderer());
    }

    @CircuitBreaker(name = "resendAlert", fallbackMethod = "resendFallback")
    public DispatchResult send(String destinationEmail, AlertPayload alert) {
        if (resend == null) {
            return new DispatchResult(DeliveryStatus.FAILED, "Resend API key is not configured");
        }
        String subject = "[SilentCore " + alert.severity() + "] " + alert.monitorName() + " - " + alert.kind();
        String manageAlertsUrl = appBaseUrl + "/alerts";

        String html = templateRenderer.renderHtml(alert, manageAlertsUrl);

        CreateEmailOptions options = CreateEmailOptions.builder()
                .from(fromEmail)
                .to(destinationEmail)
                .subject(truncate(subject, 200))
                .html(html)
                .addHeader("List-Unsubscribe", "<" + manageAlertsUrl + ">")
                .build();
        try {
            CreateEmailResponse response = resend.emails().send(options);
            String detail = response != null && response.getId() != null
                    ? "Sent via Resend (" + response.getId() + ")"
                    : "Sent via Resend";
            return new DispatchResult(DeliveryStatus.SENT, detail);
        } catch (ResendException ex) {
            throw new IllegalStateException("Resend delivery failed: " + ex.getMessage(), ex);
        }
    }

    public boolean sendTransactionalHtml(String destinationEmail, String subject, String html) {
        if (resend == null) {
            return false;
        }
        try {
            CreateEmailOptions options = CreateEmailOptions.builder()
                    .from(fromEmail)
                    .to(destinationEmail)
                    .subject(truncate(subject, 200))
                    .html(html)
                    .build();
            resend.emails().send(options);
            return true;
        } catch (ResendException ex) {
            return false;
        }
    }

    @SuppressWarnings("unused")
    private DispatchResult resendFallback(String destinationEmail, AlertPayload alert, Throwable throwable) {
        if (throwable instanceof CallNotPermittedException) {
            return new DispatchResult(DeliveryStatus.CIRCUIT_OPEN, "Resend circuit breaker is open");
        }
        return new DispatchResult(DeliveryStatus.FAILED, truncate(throwable.getMessage(), 450));
    }

    private static String normalizeBaseUrl(String raw) {
        String trimmed = (raw == null || raw.isBlank()) ? "http://localhost:5173" : raw.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static String truncate(String s, int max) {
        if (s == null || s.isBlank()) return "Unknown error";
        return s.length() <= max ? s : s.substring(0, max);
    }
}