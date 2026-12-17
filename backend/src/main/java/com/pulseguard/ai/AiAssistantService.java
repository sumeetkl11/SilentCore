package com.pulseguard.ai;

import com.pulseguard.ai.AiDtos.SimilarIncidentDto;
import com.pulseguard.ai.AiUsageLogEntity.OperationType;
import com.pulseguard.ai.GeminiClientAdapter.AssistantReplyResult;
import com.pulseguard.ai.MultiProviderLlmClient.Provider;
import com.pulseguard.checker.CheckResultEntity;
import com.pulseguard.checker.CheckResultRepository;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.incident.IncidentEntity;
import com.pulseguard.incident.IncidentService;
import com.pulseguard.monitor.MonitorEntity;
import com.pulseguard.monitor.MonitorRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

@Service
public class AiAssistantService {

    private static final String DAILY_QUOTA_PREFIX = "pulseguard:ai:daily:";
    private static final Duration DAILY_QUOTA_TTL = Duration.ofHours(26);
    private static final BigDecimal INPUT_USD_PER_1K = new BigDecimal("0.000100");
    private static final BigDecimal OUTPUT_USD_PER_1K = new BigDecimal("0.000400");
    private static final int MAX_FALLBACK_KEYS = 2048;

    public enum AssistantMode { INCIDENT_QA, HELP_GUIDE }

    public record AssistantRequest(
            @jakarta.validation.constraints.NotNull AssistantMode mode,
            UUID incidentId,
            @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(min = 3, max = 1000) String question) {}

    public record AssistantResponse(
            String answer, AssistantMode mode, UUID incidentId, String modelName,
            boolean usedByokKey, Integer dailyRemaining, List<String> citations, boolean truncated) {
        public AssistantResponse(
                String answer, AssistantMode mode, UUID incidentId, String modelName,
                boolean usedByokKey, Integer dailyRemaining, List<String> citations) {
            this(answer, mode, incidentId, modelName, usedByokKey, dailyRemaining, citations, false);
        }
    }

    private final IncidentService incidentService;
    private final MonitorRepository monitorRepository;
    private final CheckResultRepository checkResultRepository;
    private final IncidentMemoryService memoryService;
    private final AiUsageLogRepository usageLogRepository;
    private final UserApiKeyService userApiKeyService;
    private final GeminiClientAdapter geminiClient;
    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final AssistantPromptFactory promptFactory;
    private final int dailyFreeQuota;
    private final Map<String, AtomicLong> fallbackCounters = Collections.synchronizedMap(
            new LinkedHashMap<>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, AtomicLong> eldest) {
                    return size() > MAX_FALLBACK_KEYS;
                }
            });

    public AiAssistantService(
            IncidentService incidentService, MonitorRepository monitorRepository,
            CheckResultRepository checkResultRepository, IncidentMemoryService memoryService,
            AiUsageLogRepository usageLogRepository, UserApiKeyService userApiKeyService,
            GeminiClientAdapter geminiClient, ObjectProvider<StringRedisTemplate> redisProvider,
            JsonMapper jsonMapper, @Value("${pulseguard.ai.assistant-daily-free-quota:10}") int dailyFreeQuota) {
        this.incidentService = incidentService;
        this.monitorRepository = monitorRepository;
        this.checkResultRepository = checkResultRepository;
        this.memoryService = memoryService;
        this.usageLogRepository = usageLogRepository;
        this.userApiKeyService = userApiKeyService;
        this.geminiClient = geminiClient;
        this.redisProvider = redisProvider;
        this.promptFactory = new AssistantPromptFactory(jsonMapper);
        this.dailyFreeQuota = Math.max(1, dailyFreeQuota);
    }

    public AssistantResponse ask(UUID userId, AssistantRequest request) {
        return execute(userId, request, null);
    }

    /**
     * Streaming variant: emits partial answer text via onDelta as chunks arrive, then
     * returns the same AssistantResponse envelope as ask(). Providers without SSE
     * support (BYOK Gemini) emit the full answer as a single delta.
     */
    public AssistantResponse stream(UUID userId, AssistantRequest request, Consumer<String> onDelta) {
        return execute(userId, request, onDelta);
    }

    private AssistantResponse execute(UUID userId, AssistantRequest request, Consumer<String> onDelta) {
        long startNs = System.nanoTime();
        validate(request);
        String question = request.question().trim();
        IncidentEntity incident = resolveIncident(userId, request);

        Optional<UserApiKeyService.DecryptedByokConfig> byok = userApiKeyService.resolveDecryptedConfig(userId);
        if (byok.isEmpty() && !geminiClient.isEnabled()) {
            throw new PulseGuardException(
                    ErrorCode.AI_DISABLED,
                    "AI assistant is disabled because no LLM API key is configured");
        }
        Integer dailyRemaining = byok.isPresent() ? null : consumeDailyFreeQuota(userId);

        MonitorEntity monitor = null;
        List<CheckResultEntity> recentChecks = List.of();
        List<SimilarIncidentDto> similar = List.of();
        if (incident != null) {
            UUID incidentWsId = incident.getWorkspaceId();
            monitor = monitorRepository.findById(incident.getMonitorId())
                    .filter(m -> userId.equals(m.getUserId())
                            || (incidentWsId != null && incidentWsId.equals(m.getWorkspaceId())))
                    .orElse(null);
            if (monitor != null) {
                recentChecks = checkResultRepository.findByMonitorIdOrderByCheckedAtDesc(
                        monitor.getId(), PageRequest.of(0, 5));
            }
            similar = memoryService.findSimilarIncidents(userId, incident);
        }

        String sys = promptFactory.systemPrompt(request.mode());
        String ctx = promptFactory.userContextJson(request.mode(), incident, monitor, recentChecks, similar, question);
        AssistantReplyResult reply = (onDelta == null)
                ? generateReply(byok, sys, ctx)
                : generateStreamingReply(byok, sys, ctx, onDelta);
        recordUsage(userId, incident != null ? incident.getId() : null, reply, startNs);

        return new AssistantResponse(
                reply.answer(), request.mode(), incident != null ? incident.getId() : null,
                reply.modelName(), byok.isPresent(), dailyRemaining,
                AssistantPromptFactory.citations(request.mode(), incident), reply.truncated());
    }

    private static void validate(AssistantRequest request) {
        if (request == null || request.mode() == null) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Assistant mode is required");
        }
        String q = request.question() == null ? "" : request.question().trim();
        if (q.length() < 3 || q.length() > 1000) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Question must be between 3 and 1000 characters");
        }
    }

    private IncidentEntity resolveIncident(UUID userId, AssistantRequest request) {
        if (request.mode() != AssistantMode.INCIDENT_QA) return null;
        if (request.incidentId() == null) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "incidentId is required for INCIDENT_QA mode");
        }
        return incidentService.getOwnedIncident(userId, request.incidentId());
    }

    private AssistantReplyResult generateReply(
            Optional<UserApiKeyService.DecryptedByokConfig> byok, String sys, String ctx) {
        boolean usesCustomSelection = byok.isPresent()
                && !byok.get().model().equals(MultiProviderLlmClient.defaultFastModel(byok.get().provider()));
        return usesCustomSelection
                ? geminiClient.generateAssistantReply(sys, ctx, byok.get().apiKey(), byok.get().provider().name(), byok.get().model())
                : geminiClient.generateAssistantReply(sys, ctx, byok.map(UserApiKeyService.DecryptedByokConfig::apiKey).orElse(null));
    }

    private AssistantReplyResult generateStreamingReply(
            Optional<UserApiKeyService.DecryptedByokConfig> byok, String sys, String ctx, Consumer<String> onDelta) {
        if (byok.isEmpty()) {
            return geminiClient.streamAssistantReply(sys, ctx, onDelta);
        }
        UserApiKeyService.DecryptedByokConfig cfg = byok.get();
        if (cfg.provider() != Provider.GEMINI) {
            String model = (cfg.model() == null || cfg.model().isBlank())
                    ? MultiProviderLlmClient.defaultFastModel(cfg.provider())
                    : cfg.model();
            return MultiProviderLlmClient.streamChat(cfg.provider(), cfg.apiKey(), model, sys, ctx, onDelta);
        }
        // BYOK Gemini: SSE not supported; answer arrives as one delta.
        AssistantReplyResult full = generateReply(Optional.of(cfg), sys, ctx);
        onDelta.accept(full.answer());
        return full;
    }

    String buildSystemPrompt(AssistantMode mode) {
        return promptFactory.systemPrompt(mode);
    }

    String buildUserContextJson(
            AssistantMode mode, IncidentEntity incident, MonitorEntity monitor,
            List<CheckResultEntity> recentChecks, List<SimilarIncidentDto> similar, String question) {
        return promptFactory.userContextJson(mode, incident, monitor, recentChecks, similar, question);
    }

    private int consumeDailyFreeQuota(UUID userId) {
        String key = DAILY_QUOTA_PREFIX + userId + ":" + LocalDate.now(ZoneOffset.UTC);
        Long count = incrementRedisCounter(key);
        if (count == null) count = fallbackCounters.computeIfAbsent(key, ignored -> new AtomicLong(0)).incrementAndGet();
        if (count > dailyFreeQuota) {
            throw new PulseGuardException(ErrorCode.QUOTA_EXCEEDED,
                    "Daily free AI assistant quota (" + dailyFreeQuota + "/day) exceeded. Add your own LLM API key in Settings.");
        }
        return Math.max(0, dailyFreeQuota - count.intValue());
    }

    private Long incrementRedisCounter(String key) {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) return null;
        try {
            var ops = redis.opsForValue();
            if (ops == null) return null;
            Long count = ops.increment(key);
            if (count != null && count == 1L) redis.expire(key, DAILY_QUOTA_TTL);
            return count;
        } catch (DataAccessException ignored) { return null; }
    }

    private void recordUsage(UUID userId, UUID incidentId, AssistantReplyResult reply, long startNs) {
        int latencyMs = (int) Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
        String model = (reply.modelName() == null || reply.modelName().isBlank())
                ? MultiProviderLlmClient.defaultFastModel(Provider.GROQ)
                : reply.modelName();
        BigDecimal inCost = BigDecimal.valueOf(reply.promptTokens()).divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP).multiply(INPUT_USD_PER_1K);
        BigDecimal outCost = BigDecimal.valueOf(reply.completionTokens()).divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP).multiply(OUTPUT_USD_PER_1K);
        usageLogRepository.save(new AiUsageLogEntity(
                userId, incidentId, OperationType.ASSISTANT_CHAT, model,
                reply.promptTokens(), reply.completionTokens(), latencyMs, false,
                inCost.add(outCost).setScale(6, RoundingMode.HALF_UP), Instant.now()));
    }
}
