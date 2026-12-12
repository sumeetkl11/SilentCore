package com.pulseguard.alert;

import com.pulseguard.alert.AlertDeliveryEntity.DeliveryStatus;
import com.pulseguard.alert.AlertDtos.AlertPayload;
import com.pulseguard.alert.AlertDtos.DispatchResult;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.SsrfGuard;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

@Component
public class WebhookAlertClient {

    private final SsrfGuard ssrfGuard;
    private final RestClient restClient;

    @Autowired
    public WebhookAlertClient(SsrfGuard ssrfGuard, ObjectProvider<RestClient> restClientProvider) {
        this.ssrfGuard = ssrfGuard;
        RestClient provided = restClientProvider != null ? restClientProvider.getIfAvailable() : null;
        if (provided != null) {
            this.restClient = provided;
        } else {
            HttpClient httpClient = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();
            JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
            factory.setReadTimeout(Duration.ofSeconds(5));
            this.restClient = RestClient.builder().requestFactory(factory).build();
        }
    }

    @CircuitBreaker(name = "webhookAlert", fallbackMethod = "webhookFallback")
    public DispatchResult send(String destinationUrl, AlertPayload alert) {
        URI target;
        try {
            target = ssrfGuard.validateAndResolve(destinationUrl);
            if (!"https".equalsIgnoreCase(target.getScheme())) {
                return new DispatchResult(DeliveryStatus.FAILED, "Webhook destination must use https://");
            }
        } catch (PulseGuardException ex) {
            return new DispatchResult(DeliveryStatus.FAILED, truncate(ex.getMessage(), 450));
        }

        Map<String, Object> body = Map.of(
                "incidentId", alert.incidentId() != null ? alert.incidentId().toString() : "",
                "monitorId", alert.monitorId() != null ? alert.monitorId().toString() : "",
                "monitorName", alert.monitorName() != null ? alert.monitorName() : "",
                "kind", alert.kind(),
                "severity", alert.severity(),
                "summary", alert.summary() != null ? alert.summary() : "",
                "occurredAt", String.valueOf(alert.occurredAt()));

        restClient.post()
                .uri(target)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
        return new DispatchResult(DeliveryStatus.SENT, "Webhook delivered");
    }

    @SuppressWarnings("unused")
    private DispatchResult webhookFallback(String destinationUrl, AlertPayload alert, Throwable throwable) {
        if (throwable instanceof CallNotPermittedException) {
            return new DispatchResult(DeliveryStatus.CIRCUIT_OPEN, "Webhook circuit breaker is open");
        }
        return new DispatchResult(DeliveryStatus.FAILED, truncate(throwable.getMessage(), 450));
    }

    private static String truncate(String s, int max) {
        if (s == null || s.isBlank()) return "Webhook delivery failed";
        return s.length() <= max ? s : s.substring(0, max);
    }
}
