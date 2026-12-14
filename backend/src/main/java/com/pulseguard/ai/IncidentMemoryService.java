package com.pulseguard.ai;

import com.pulseguard.ai.AiDtos.SimilarIncidentDto;
import com.pulseguard.ai.AiUsageLogEntity.OperationType;
import com.pulseguard.ai.GeminiClientAdapter.EmbeddingResult;
import com.pulseguard.ai.IncidentMemoryRepository.SimilarMemoryProjection;
import com.pulseguard.incident.IncidentEntity;
import com.pulseguard.incident.IncidentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class IncidentMemoryService {

    private static final Logger log = LoggerFactory.getLogger(IncidentMemoryService.class);
    private static final UUID NO_EXCLUDE_ID = new UUID(0L, 0L);
    private static final BigDecimal EMBED_USD_PER_1K_TOKENS = new BigDecimal("0.000150");
    private static final int MIN_MEMORY_CHARS = 10;
    private static final int MAX_MEMORY_CHARS = 3000;

    private final IncidentMemoryRepository memoryRepository;
    private final IncidentRepository incidentRepository;
    private final AiUsageLogRepository usageLogRepository;
    private final GeminiClientAdapter geminiClient;
    private final boolean pgVectorEnabled;

    public IncidentMemoryService(
            IncidentMemoryRepository memoryRepository,
            IncidentRepository incidentRepository,
            AiUsageLogRepository usageLogRepository,
            GeminiClientAdapter geminiClient,
            DataSource dataSource) {
        this.memoryRepository = memoryRepository;
        this.incidentRepository = incidentRepository;
        this.usageLogRepository = usageLogRepository;
        this.geminiClient = geminiClient;
        this.pgVectorEnabled = detectPostgres(dataSource);
    }

    @Transactional
    public void embedResolvedIncident(IncidentEntity incident) {
        if (incident == null || incident.getId() == null || !geminiClient.isEnabled()) {
            return;
        }
        String memoryText = buildMemoryText(incident);
        if (memoryText.length() < MIN_MEMORY_CHARS) {
            return;
        }
        long startNs = System.nanoTime();
        Optional<EmbeddingResult> embedded = geminiClient.embedText(memoryText);
        if (embedded.isEmpty()) {
            return;
        }
        EmbeddingResult result = embedded.get();
        Instant now = Instant.now();
        IncidentMemoryEntity entity = memoryRepository.findByIncidentId(incident.getId()).orElse(null);
        UUID wsId = incident.getWorkspaceId();
        if (entity == null) {
            entity = new IncidentMemoryEntity(incident.getId(), incident.getUserId(), memoryText, result.vector(), now);
            entity.setWorkspaceId(wsId);
        } else {
            entity.updateMemory(memoryText, result.vector());
            entity.setWorkspaceId(wsId);
        }
        memoryRepository.save(entity);
        recordEmbedUsage(incident.getUserId(), incident.getId(), OperationType.INCIDENT_EMBED, result, startNs, now);
    }

    @Transactional
    public List<SimilarIncidentDto> findSimilarIncidents(UUID userId, IncidentEntity target) {
        if (userId == null || target == null || !geminiClient.isEnabled()) {
            return List.of();
        }
        String queryText = buildMemoryText(target);
        if (queryText.isBlank()) {
            return List.of();
        }
        long startNs = System.nanoTime();
        Optional<EmbeddingResult> embedded = geminiClient.embedText(queryText);
        if (embedded.isEmpty()) {
            return List.of();
        }
        EmbeddingResult result = embedded.get();
        recordEmbedUsage(userId, target.getId(), OperationType.SIMILARITY_QUERY, result, startNs, Instant.now());

        UUID excludeId = target.getId() != null ? target.getId() : NO_EXCLUDE_ID;
        UUID wsId = target.getWorkspaceId();
        if (pgVectorEnabled) {
            List<SimilarMemoryProjection> rows = wsId != null
                    ? memoryRepository.findTop3SimilarPgVector(wsId, excludeId, toVectorLiteral(result.vector()))
                    : memoryRepository.findTop3SimilarLegacyPgVector(userId, excludeId, toVectorLiteral(result.vector()));
            return rows.stream()
                    .map(r -> new SimilarIncidentDto(
                            r.getIncidentId(), r.getSummary(), r.getResolutionNote(), r.getSimilarityScore(), r.getResolvedAt()))
                    .toList();
        }
        return findTop3InJvm(userId, wsId, excludeId, result.vector());
    }

    private List<SimilarIncidentDto> findTop3InJvm(UUID userId, UUID workspaceId, UUID excludeId, float[] queryVec) {
        List<IncidentMemoryEntity> candidates = workspaceId != null
                ? memoryRepository.findByWorkspaceIdAndIncidentIdNot(workspaceId, excludeId)
                : memoryRepository.findByUserIdAndWorkspaceIdIsNullAndIncidentIdNot(userId, excludeId);
        if (candidates.isEmpty()) {
            return List.of();
        }
        Map<UUID, IncidentEntity> incidentsById = incidentRepository.findAllById(
                        candidates.stream().map(IncidentMemoryEntity::getIncidentId).toList())
                .stream()
                .collect(Collectors.toMap(IncidentEntity::getId, Function.identity()));

        record ScoredMemory(IncidentMemoryEntity mem, double score) {}
        return candidates.stream()
                .map(mem -> new ScoredMemory(mem, cosineSimilarity(queryVec, mem.getEmbedding())))
                .filter(s -> s.score() > 0.0)
                .sorted(Comparator.comparingDouble(ScoredMemory::score).reversed())
                .limit(3)
                .map(s -> {
                    IncidentEntity inc = incidentsById.get(s.mem().getIncidentId());
                    return new SimilarIncidentDto(
                            s.mem().getIncidentId(),
                            inc != null ? inc.getSummary() : s.mem().getMemoryText(),
                            inc != null && inc.getResolutionNote() != null ? inc.getResolutionNote() : "",
                            s.score(),
                            inc != null ? inc.getResolvedAt() : s.mem().getCreatedAt());
                })
                .toList();
    }

    private void recordEmbedUsage(
            UUID userId, UUID incidentId, OperationType op, EmbeddingResult result, long startNs, Instant now) {
        int latencyMs = (int) Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
        BigDecimal cost = BigDecimal.valueOf(result.promptTokens())
                .divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP)
                .multiply(EMBED_USD_PER_1K_TOKENS)
                .setScale(6, RoundingMode.HALF_UP);
        usageLogRepository.save(new AiUsageLogEntity(
                userId, incidentId, op, result.modelName(), result.promptTokens(), 0, latencyMs, false, cost, now));
    }

    static String buildMemoryText(IncidentEntity incident) {
        List<String> parts = new ArrayList<>();
        parts.add(incident.getKind().name() + ": " + incident.getSummary());
        JsonNode diff = incident.getStructuralDiff();
        if (diff != null && diff.has("changes") && diff.get("changes").isArray()) {
            for (JsonNode change : diff.get("changes")) {
                String path = change.path("path").asString("");
                String type = change.path("changeType").asString("");
                if (!path.isBlank()) {
                    parts.add(path + " (" + type + ")");
                }
            }
        }
        if (incident.getResolutionNote() != null && !incident.getResolutionNote().isBlank()) {
            parts.add("Resolution: " + incident.getResolutionNote().trim());
        }
        String joined = String.join(" | ", parts).trim();
        return joined.length() > MAX_MEMORY_CHARS ? joined.substring(0, MAX_MEMORY_CHARS) : joined;
    }

    private static double cosineSimilarity(float[] a, float[] b) {
        if (a == null || b == null || a.length != b.length) return 0.0;
        double dot = 0.0, normA = 0.0, normB = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += (double) a[i] * b[i];
            normA += (double) a[i] * a[i];
            normB += (double) b[i] * b[i];
        }
        double denom = Math.sqrt(normA) * Math.sqrt(normB);
        return denom == 0.0 ? 0.0 : Math.max(0.0, dot / denom);
    }

    private static String toVectorLiteral(float[] vec) {
        StringBuilder sb = new StringBuilder(vec.length * 8).append('[');
        for (int i = 0; i < vec.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(vec[i]);
        }
        return sb.append(']').toString();
    }

    private static boolean detectPostgres(DataSource dataSource) {
        try (Connection conn = dataSource.getConnection()) {
            String product = conn.getMetaData().getDatabaseProductName();
            return product != null && product.toLowerCase(Locale.ROOT).contains("postgres");
        } catch (SQLException ex) {
            log.warn("Could not inspect database product name, assuming H2 fallback: {}", ex.getMessage());
            return false;
        }
    }
}
