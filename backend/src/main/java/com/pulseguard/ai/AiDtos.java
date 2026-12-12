package com.pulseguard.ai;

import com.pulseguard.ai.AiUsageLogEntity.OperationType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AiDtos {

    private AiDtos() {
    }

    public record AiExplanationDto(
            String summary,
            String probableImpact,
            List<String> recommendedChecks,
            List<String> evidenceCitations
    ) {
        public AiExplanationDto {
            recommendedChecks = recommendedChecks == null ? List.of() : List.copyOf(recommendedChecks);
            evidenceCitations = evidenceCitations == null ? List.of() : List.copyOf(evidenceCitations);
        }
    }

    public record SimilarIncidentDto(
            UUID incidentId,
            String summary,
            String resolutionNote,
            double similarityScore,
            Instant resolvedAt
    ) {
    }

    public record AiUsageLogDto(
            UUID id,
            UUID incidentId,
            OperationType operationType,
            String modelName,
            int promptTokens,
            int completionTokens,
            int latencyMs,
            boolean cacheHit,
            BigDecimal estimatedCostUsd,
            Instant createdAt
    ) {
        public static AiUsageLogDto from(AiUsageLogEntity entity) {
            return new AiUsageLogDto(
                    entity.getId(),
                    entity.getIncidentId(),
                    entity.getOperationType(),
                    entity.getModelName(),
                    entity.getPromptTokens(),
                    entity.getCompletionTokens(),
                    entity.getLatencyMs(),
                    entity.isCacheHit(),
                    entity.getEstimatedCostUsd(),
                    entity.getCreatedAt());
        }
    }

    public record AiUsageSummaryDto(
            long totalTokens,
            double cacheHitRate,
            BigDecimal estimatedCostUsd,
            List<AiUsageLogDto> logs
    ) {
    }
}
