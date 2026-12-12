package com.pulseguard.chaos;

import com.pulseguard.chaos.ChaosStateService.ChaosMode;
import com.pulseguard.chaos.ChaosStateService.ChaosSnapshot;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Controllable Chaos Simulator endpoints for state management and deterministic fault injection.
 */
@RestController
@RequestMapping("/api/v1/chaos")
public class ChaosController {

    private static final String HTML_ERROR_PAGE =
            "<!doctype html><html><body><h1>502 Bad Gateway</h1><p>Upstream proxy returned HTML</p></body></html>";

    private final ChaosStateService chaosStateService;
    private final long latencyMs;

    public ChaosController(
            ChaosStateService chaosStateService,
            @Value("${pulseguard.chaos.latency-ms:3000}") long latencyMs) {
        this.chaosStateService = chaosStateService;
        this.latencyMs = latencyMs;
    }

    public record ChaosStateResponse(ChaosMode mode, String targetEndpointUrl, Instant updatedAt) {
    }

    public record UpdateChaosStateRequest(@NotNull(message = "mode is required") ChaosMode mode) {
    }

    public record UpdateChaosStateResponse(ChaosMode mode, Instant updatedAt) {
    }

    @GetMapping("/state")
    public ChaosStateResponse getState() {
        ChaosSnapshot snapshot = chaosStateService.current();
        return new ChaosStateResponse(snapshot.mode(), chaosStateService.targetEndpointUrl(), snapshot.updatedAt());
    }

    @PutMapping("/state")
    public UpdateChaosStateResponse updateState(@Valid @RequestBody UpdateChaosStateRequest request) {
        ChaosSnapshot snapshot = chaosStateService.setMode(request.mode());
        return new UpdateChaosStateResponse(snapshot.mode(), snapshot.updatedAt());
    }

    @GetMapping("/target")
    public ResponseEntity<Object> target() {
        return switch (chaosStateService.current().mode()) {
            case HEALTHY_JSON -> jsonOk(healthyPayload(true, 4999));
            case HTTP_500 -> ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "error", "CHAOS_INJECTED_HTTP_500",
                            "message", "Simulated upstream HTTP 500 failure"));
            case LATENCY_3S -> {
                sleepLatency();
                yield jsonOk(healthyPayload(true, 4999));
            }
            case SCHEMA_BREAK_MISSING_FIELD -> jsonOk(healthyPayload(false, 4999));
            case SCHEMA_BREAK_TYPE_FLIP -> jsonOk(healthyPayload(true, "4999.00"));
            case NON_JSON_HTML -> ResponseEntity.ok()
                    .contentType(MediaType.TEXT_HTML)
                    .body(HTML_ERROR_PAGE);
        };
    }

    private static ResponseEntity<Object> jsonOk(Map<String, Object> body) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(body);
    }

    private static Map<String, Object> healthyPayload(boolean includeTrackingId, Object amountCents) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("order_id", "ord_9001");
        if (includeTrackingId) {
            data.put("tracking_id", "trk_4482");
        }
        data.put("amount_cents", amountCents);
        data.put("items", List.of(Map.of("sku", "pg-pro", "qty", 1)));
        return Map.of("status", "ok", "data", data);
    }

    private void sleepLatency() {
        if (latencyMs <= 0) {
            return;
        }
        try {
            Thread.sleep(latencyMs);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
