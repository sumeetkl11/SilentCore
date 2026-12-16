package com.pulseguard.ai;

import com.pulseguard.ai.AiDtos.AiExplanationDto;
import com.pulseguard.ai.AiDtos.AiUsageLogDto;
import com.pulseguard.ai.AiDtos.AiUsageSummaryDto;
import com.pulseguard.ai.AiDtos.SimilarIncidentDto;
import com.pulseguard.ai.AiUsageLogEntity.OperationType;
import com.pulseguard.ai.GeminiClientAdapter.GenerationResult;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.incident.IncidentEntity;
import com.pulseguard.incident.IncidentRepository;
import com.pulseguard.incident.IncidentService;
import com.pulseguard.monitor.MonitorEntity;
import com.pulseguard.monitor.MonitorRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class DriftExplainerService {

    private static final String CACHE_PREFIX = "pulseguard:ai:diff:";
    private static final Duration CACHE_TTL = Duration.ofHours(24);
    private static final BigDecimal INPUT_USD_PER_1K = new BigDecimal("0.000100");
    private static final BigDecimal OUTPUT_USD_PER_1K = new BigDecimal("0.000400");

    private final IncidentService incidentService;
    private final IncidentRepository incidentRepository;
    private final MonitorRepository monitorRepository;
    private final IncidentMemoryService memoryService;
    private final AiUsageLogRepository usageLogRepository;
    private final UserApiKeyService userApiKeyService;
    private final GeminiClientAdapter geminiClient;
    private final StringRedisTemplate redisTemplate;
    private final JsonMapper jsonMapper;

    public DriftExplainerService(
            IncidentService incidentService,
            IncidentRepository incidentRepository,
            MonitorRepository monitorRepository,
            IncidentMemoryService memoryService,
            AiUsageLogRepository usageLogRepository,
            UserApiKeyService userApiKeyService,
            GeminiClientAdapter geminiClient,
            StringRedisTemplate redisTemplate,
            JsonMapper jsonMapper) {
        this.incidentService = incidentService;
        this.incidentRepository = incidentRepository;
        this.monitorRepository = monitorRepository;
        this.memoryService = memoryService;
        this.usageLogRepository = usageLogRepository;
        this.userApiKeyService = userApiKeyService;
        this.geminiClient = geminiClient;
        this.redisTemplate = redisTemplate;
        this.jsonMapper = jsonMapper;
    }

    @Transactional
    public AiExplanationDto explainDrift(UUID userId, UUID incidentId) {
        long startNs = System.nanoTime();
        IncidentEntity incident = incidentService.getOwnedIncident(userId, incidentId);
        String fingerprint = resolveDiffFingerprint(incident);

        AiExplanationDto cached = findCachedExplanation(userId, incident, fingerprint);
        if (cached != null) {
            attachIfNeeded(incident, cached);
            recordUsage(userId, incidentId, geminiClient.explainModel(), 0, 0, startNs, true, BigDecimal.ZERO);
            return cached;
        }

        String monitorName = monitorRepository.findById(incident.getMonitorId())
                .map(MonitorEntity::getName)
                .orElse("Unknown monitor");
        List<SimilarIncidentDto> similar = memoryService.findSimilarIncidents(userId, incident);
        String prompt = buildValueFreePrompt(monitorName, incident, similar);

        var byok = userApiKeyService.resolveDecryptedConfig(userId);
        GenerationResult result = byok.isPresent()
                ? geminiClient.generateDriftExplanation(prompt, byok.get().apiKey(), byok.get().provider().name(), byok.get().model())
                : geminiClient.generateDriftExplanation(prompt);
        writeRedisCache(CACHE_PREFIX + fingerprint, result.explanation());
        incident.attachAiExplanation(jsonMapper.valueToTree(result.explanation()));
        incidentRepository.save(incident);

        BigDecimal cost = estimateCost(result.promptTokens(), result.completionTokens());
        recordUsage(userId, incidentId, result.modelName(), result.promptTokens(), result.completionTokens(), startNs, false, cost);
        return result.explanation();
    }

    @Transactional(readOnly = true)
    public AiUsageSummaryDto getUsageSummary(UUID userId, int days) {
        if (days < 1 || days > 365) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "days must be between 1 and 365");
        }
        Instant since = Instant.now().minus(days, ChronoUnit.DAYS);
        List<AiUsageLogEntity> entities = usageLogRepository.findByUserIdAndCreatedAtAfterOrderByCreatedAtDesc(userId, since);
        long totalTokens = entities.stream()
                .mapToLong(e -> (long) e.getPromptTokens() + e.getCompletionTokens())
                .sum();
        long cacheHits = entities.stream().filter(AiUsageLogEntity::isCacheHit).count();
        double cacheHitRate = entities.isEmpty() ? 0.0 : (double) cacheHits / entities.size();
        BigDecimal totalCost = entities.stream()
                .map(AiUsageLogEntity::getEstimatedCostUsd)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(6, RoundingMode.HALF_UP);
        List<AiUsageLogDto> logs = entities.stream().map(AiUsageLogDto::from).toList();
        return new AiUsageSummaryDto(totalTokens, cacheHitRate, totalCost, logs);
    }

    private AiExplanationDto findCachedExplanation(UUID userId, IncidentEntity target, String fingerprint) {
        AiExplanationDto fromRedis = readRedisCache(CACHE_PREFIX + fingerprint);
        if (fromRedis != null) {
            return fromRedis;
        }
        for (IncidentEntity existing : incidentRepository.findByUserIdOrderByOpenedAtDesc(userId)) {
            if (existing.getAiExplanation() != null && fingerprint.equals(resolveDiffFingerprint(existing))) {
                return parseExplanation(existing.getAiExplanation());
            }
        }
        return target.getAiExplanation() != null ? parseExplanation(target.getAiExplanation()) : null;
    }

    private void attachIfNeeded(IncidentEntity incident, AiExplanationDto explanation) {
        if (incident.getAiExplanation() == null) {
            incident.attachAiExplanation(jsonMapper.valueToTree(explanation));
            incidentRepository.save(incident);
        }
    }

    private String resolveDiffFingerprint(IncidentEntity incident) {
        JsonNode diff = incident.getStructuralDiff();
        if (diff != null && diff.hasNonNull("diffFingerprint")) {
            String fp = diff.get("diffFingerprint").asString("");
            if (!fp.isBlank()) {
                return fp;
            }
        }
        String raw = incident.getKind().name() + ":" + incident.getSummary() + ":" + (diff == null ? "" : diff.toString());
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private String buildValueFreePrompt(String monitorName, IncidentEntity incident, List<SimilarIncidentDto> similar) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are SilentCore's SRE drift analyst. Explain the API incident strictly using ONLY the value-free structural facts below.\n");
        sb.append("Never invent field values, endpoints, or causes not supported by the citations.\n\n");
        sb.append("Monitor: ").append(monitorName).append('\n');
        sb.append("Kind: ").append(incident.getKind()).append('\n');
        sb.append("Severity: ").append(incident.getSeverity()).append('\n');
        sb.append("Summary: ").append(incident.getSummary()).append('\n');
        if (incident.getStructuralDiff() != null) {
            sb.append("Structural Diff JSON:\n").append(incident.getStructuralDiff().toPrettyString()).append('\n');
        }
        if (!similar.isEmpty()) {
            sb.append("\nSimilar Past Resolved Incidents:\n");
            for (SimilarIncidentDto s : similar) {
                sb.append("- ").append(s.summary()).append(" | Resolution: ").append(s.resolutionNote()).append('\n');
            }
        }
        sb.append("\nReturn JSON with fields: summary, probableImpact, recommendedChecks (array), evidenceCitations (array of exact diff paths or past incident summaries).");
        return sb.toString();
    }

    private void recordUsage(
            UUID userId, UUID incidentId, String modelName, int promptTokens,
            int completionTokens, long startNs, boolean cacheHit, BigDecimal costUsd) {
        int latencyMs = (int) Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
        String effectiveModel = (modelName == null || modelName.isBlank()) ? geminiClient.explainModel() : modelName;
        usageLogRepository.save(new AiUsageLogEntity(
                userId, incidentId, OperationType.DRIFT_EXPLAIN, effectiveModel,
                promptTokens, completionTokens, latencyMs, cacheHit, costUsd, Instant.now()));
    }

    private static BigDecimal estimateCost(int promptTokens, int completionTokens) {
        BigDecimal inCost = BigDecimal.valueOf(promptTokens)
                .divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP)
                .multiply(INPUT_USD_PER_1K);
        BigDecimal outCost = BigDecimal.valueOf(completionTokens)
                .divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP)
                .multiply(OUTPUT_USD_PER_1K);
        return inCost.add(outCost).setScale(6, RoundingMode.HALF_UP);
    }

    private AiExplanationDto parseExplanation(JsonNode node) {
        try {
            return jsonMapper.treeToValue(node, AiExplanationDto.class);
        } catch (JacksonException ex) {
            return null;
        }
    }

    private AiExplanationDto readRedisCache(String key) {
        ValueOperations<String, String> ops = redisTemplate == null ? null : redisTemplate.opsForValue();
        if (ops == null) return null;
        try {
            String raw = ops.get(key);
            return (raw == null || raw.isBlank()) ? null : jsonMapper.readValue(raw, AiExplanationDto.class);
        } catch (DataAccessException | JacksonException ex) {
            return null;
        }
    }

    private void writeRedisCache(String key, AiExplanationDto dto) {
        ValueOperations<String, String> ops = redisTemplate == null ? null : redisTemplate.opsForValue();
        if (ops == null) return;
        try {
            ops.set(key, jsonMapper.writeValueAsString(dto), CACHE_TTL);
        } catch (DataAccessException | JacksonException ignored) {
        }
    }
}