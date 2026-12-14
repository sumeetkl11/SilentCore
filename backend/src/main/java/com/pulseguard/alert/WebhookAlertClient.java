package com.pulseguard.alert;

import com.pulseguard.alert.AlertDeliveryEntity.DeliveryStatus;
import com.pulseguard.alert.AlertDtos.AlertPayload;
import com.pulseguard.alert.AlertDtos.DispatchResult;
import com.pulseguard.common.PinnedHttpClientFactory;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.SsrfGuard;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import jakarta.annotation.PreDestroy;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;

@Component
public class WebhookAlertClient implements AutoCloseable {

    private final SsrfGuard ssrfGuard;
    private final RestClient restClient;
    private final CloseableHttpClient ownedClient;

    @Autowired
    public WebhookAlertClient(SsrfGuard ssrfGuard, ObjectProvider<RestClient> restClientProvider) {
        this.ssrfGuard = ssrfGuard;
        RestClient provided = restClientProvider != null ? restClientProvider.getIfAvailable() : null;
        if (provided != null) {
            this.restClient = provided;
            this.ownedClient = null;
        } else {
            this.ownedClient = PinnedHttpClientFactory.buildClient(null, 32, 8, 5_000, 5_000);
            HttpComponentsClientHttpRequestFactory factory = new HttpComponentsClientHttpRequestFactory(ownedClient);
            factory.setReadTimeout(Duration.ofSeconds(5));
            this.restClient = RestClient.builder().requestFactory(factory).build();
        }
    }

    @CircuitBreaker(name = "webhookAlert", fallbackMethod = "webhookFallback")
    public DispatchResult send(String destinationUrl, AlertPayload alert) {
        SsrfGuard.ResolvedTarget resolved;
        try {
            resolved = ssrfGuard.validateAndResolveAddresses(destinationUrl, false);
            if (!"https".equalsIgnoreCase(resolved.uri().getScheme())) {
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

        PinnedHttpClientFactory.withPinnedTarget(resolved, () -> {
            restClient.post()
                    .uri(resolved.uri())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            return null;
        });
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

    @PreDestroy
    @Override
    public void close() {
        if (ownedClient != null) {
            try { ownedClient.close(); } catch (IOException ignored) {}
        }
    }
}
