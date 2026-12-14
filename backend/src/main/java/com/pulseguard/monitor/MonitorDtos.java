package com.pulseguard.monitor;

import com.pulseguard.monitor.MonitorEntity.HealthState;
import com.pulseguard.monitor.MonitorEntity.HttpMethod;
import com.pulseguard.monitor.MonitorEntity.PresetMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class MonitorDtos {

    private MonitorDtos() {
    }

    public record MonitorSummaryDto(
            UUID id,
            String name,
            String targetUrl,
            HttpMethod httpMethod,
            PresetMode presetMode,
            int intervalSeconds,
            HealthState healthState,
            int consecutiveFailures,
            Integer sslDaysRemaining,
            boolean paused,
            boolean driftDetectionEnabled,
            String latestDriftSeverity,
            Integer lastLatencyMs,
            Instant nextCheckAt,
            UUID groupId,
            String roleLabel
    ) {
        public static MonitorSummaryDto from(MonitorEntity e) {
            return new MonitorSummaryDto(
                    e.getId(), e.getName(), e.getTargetUrl(), e.getHttpMethod(),
                    e.getPresetMode(), e.getIntervalSeconds(), e.getHealthState(),
                    e.getConsecutiveFailures(), e.getSslDaysRemaining(), e.isPaused(),
                    e.isDriftDetectionEnabled(), "NONE", null, e.getNextCheckAt(),
                    e.getGroupId(), e.getRoleLabel());
        }
    }

    public record BatchCreateMonitorsRequest(
            @Size(max = 80) String stackName,
            @NotEmpty @Size(min = 1, max = 5) List<@NotNull @Valid CreateMonitorRequest> endpoints
    ) {
    }

    public record BatchCreateMonitorsResponse(List<MonitorDetailDto> created) {
    }

    public record MonitorDetailDto(
            UUID id,
            String name,
            String targetUrl,
            HttpMethod httpMethod,
            PresetMode presetMode,
            int intervalSeconds,
            HealthState healthState,
            int consecutiveFailures,
            Integer sslDaysRemaining,
            boolean paused,
            boolean driftDetectionEnabled,
            String latestDriftSeverity,
            Integer lastLatencyMs,
            Instant nextCheckAt,
            String requestBody,
            List<String> headerNamesPreview,
            int degradedLatencyMs,
            int timeoutMs,
            Object activeBaseline,
            List<Object> recentRollups,
            UUID groupId,
            String roleLabel,
            String sslIssuer,
            Instant sslExpiresAt,
            List<MonitorEntity.JourneyStep> journeySteps
    ) {
        public static MonitorDetailDto from(MonitorEntity e) {
            return from(e, null, List.of());
        }

        public static MonitorDetailDto from(MonitorEntity e, Object activeBaseline, List<?> recentRollups) {
            return new MonitorDetailDto(
                    e.getId(), e.getName(), e.getTargetUrl(), e.getHttpMethod(),
                    e.getPresetMode(), e.getIntervalSeconds(), e.getHealthState(),
                    e.getConsecutiveFailures(), e.getSslDaysRemaining(), e.isPaused(),
                    e.isDriftDetectionEnabled(), "NONE", null, e.getNextCheckAt(),
                    e.getRequestBody(), e.getHeaderNamesPreview(),
                    e.getDegradedLatencyMs(), e.getTimeoutMs(), activeBaseline, List.copyOf(recentRollups),
                    e.getGroupId(), e.getRoleLabel(), e.getSslIssuer(), e.getSslExpiresAt(), e.getJourneySteps());
        }
    }

    public record CreateMonitorRequest(
            @NotBlank @Size(min = 2, max = 120) String name,
            @NotBlank @Size(min = 10, max = 2048) String targetUrl,
            @NotNull HttpMethod httpMethod,
            @Size(max = 16384) String requestBody,
            Map<String, String> headers,
            PresetMode presetMode,
            Integer intervalSeconds,
            Integer degradedLatencyMs,
            Integer timeoutMs,
            Boolean driftDetectionEnabled
    ) {
    }

    public record UpdateMonitorRequest(
            @Size(min = 2, max = 120) String name,
            @Size(min = 10, max = 2048) String targetUrl,
            HttpMethod httpMethod,
            @Size(max = 16384) String requestBody,
            Map<String, String> headers,
            PresetMode presetMode,
            Integer intervalSeconds,
            Integer degradedLatencyMs,
            Integer timeoutMs,
            Boolean driftDetectionEnabled,
            Boolean paused
    ) {
    }
}
