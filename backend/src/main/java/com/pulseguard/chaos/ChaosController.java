package com.pulseguard.chaos;

import com.pulseguard.chaos.ChaosStateService.ChaosMode;
import com.pulseguard.chaos.ChaosStateService.ChaosSnapshot;
import com.pulseguard.common.SecurityActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Controllable Chaos Simulator endpoints for per-user state management, telemetry, and fault injection.
 */
@RestController
@RequestMapping("/api/v1/chaos")
public class ChaosController {

    private static final String HTML_ERROR_PAGE =
            "<!doctype html><html><body><h1>502 Bad Gateway</h1><p>Upstream proxy returned HTML</p></body></html>";

    private final ChaosStateService chaosStateService;
    private final JsonMapper jsonMapper;
    private final long latencyMs;
    private final String expectedJsonPreview;

    public ChaosController(
            ChaosStateService chaosStateService,
            JsonMapper jsonMapper,
            @Value("${pulseguard.chaos.latency-ms:3000}") long latencyMs) {
        this.chaosStateService = chaosStateService;
        this.jsonMapper = jsonMapper;
        this.latencyMs = latencyMs;
        this.expectedJsonPreview = toPrettyJson(healthyPayload(true, 4999));
    }

    public record ChaosStateResponse(
            ChaosMode mode,
            String targetEndpointUrl,
            Instant updatedAt,
            long totalHits,
            Instant lastHitAt,
            Integer lastStatusCode,
            Integer lastLatencyMs,
            String expectedJsonPreview,
            String activeResponsePreview) {
    }

    public record UpdateChaosStateRequest(@NotNull(message = "mode is required") ChaosMode mode) {
    }

    @GetMapping("/state")
    public ChaosStateResponse getState(@AuthenticationPrincipal Jwt jwt) {
        UUID userId = SecurityActor.currentUserId(jwt);
        return toResponse(userId, chaosStateService.current(userId));
    }

    @PutMapping("/state")
    public ChaosStateResponse updateState(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateChaosStateRequest request) {
        UUID userId = SecurityActor.currentUserId(jwt);
        return toResponse(userId, chaosStateService.setMode(userId, request.mode()));
    }

    @GetMapping("/target/{userId}")
    public ResponseEntity<Object> targetForUser(@PathVariable UUID userId) {
        long startNanos = System.nanoTime();
        ResponseEntity<Object> response = buildTargetResponse(chaosStateService.current(userId).mode());
        int elapsedMs = (int) Math.max(0L, (System.nanoTime() - startNanos) / 1_000_000L);
        chaosStateService.recordHit(userId, response.getStatusCode().value(), elapsedMs);
        return response;
    }

    @GetMapping("/target")
    public ResponseEntity<Object> target() {
        long startNanos = System.nanoTime();
        ResponseEntity<Object> response = buildTargetResponse(chaosStateService.current().mode());
        int elapsedMs = (int) Math.max(0L, (System.nanoTime() - startNanos) / 1_000_000L);
        chaosStateService.recordHit(response.getStatusCode().value(), elapsedMs);
        return response;
    }

    private ChaosStateResponse toResponse(UUID userId, ChaosSnapshot snapshot) {
        return new ChaosStateResponse(
                snapshot.mode(),
                chaosStateService.targetEndpointUrl(userId),
                snapshot.updatedAt(),
                snapshot.totalHits(),
                snapshot.lastHitAt(),
                snapshot.lastStatusCode(),
                snapshot.lastLatencyMs(),
                expectedJsonPreview,
                activeResponsePreview(snapshot.mode()));
    }

    private ResponseEntity<Object> buildTargetResponse(ChaosMode mode) {
        return switch (mode) {
            case HEALTHY_JSON -> jsonOk(healthyPayload(true, 4999));
            case HTTP_500 -> ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(http500Payload());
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

    private String activeResponsePreview(ChaosMode mode) {
        return switch (mode) {
            case HEALTHY_JSON, LATENCY_3S -> expectedJsonPreview;
            case HTTP_500 -> toPrettyJson(http500Payload());
            case SCHEMA_BREAK_MISSING_FIELD -> toPrettyJson(healthyPayload(false, 4999));
            case SCHEMA_BREAK_TYPE_FLIP -> toPrettyJson(healthyPayload(true, "4999.00"));
            case NON_JSON_HTML -> HTML_ERROR_PAGE;
        };
    }

    private String toPrettyJson(Map<String, Object> body) {
        return jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(body);
    }

    private static ResponseEntity<Object> jsonOk(Map<String, Object> body) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(body);
    }

    private static Map<String, Object> http500Payload() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", "CHAOS_INJECTED_HTTP_500");
        body.put("message", "Simulated upstream HTTP 500 failure");
        return body;
    }

    private static Map<String, Object> healthyPayload(boolean includeTrackingId, Object amountCents) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("order_id", "ord_9001");
        if (includeTrackingId) {
            data.put("tracking_id", "trk_4482");
        }
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("sku", "pg-pro");
        item.put("qty", 1);
        data.put("amount_cents", amountCents);
        data.put("items", List.of(item));
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("status", "ok");
        root.put("data", data);
        return root;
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
