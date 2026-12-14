package com.pulseguard.monitor;

import com.pulseguard.monitor.MonitorDtos.MonitorSummaryDto;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Component
public class MonitorCacheHelper {

    private static final String CACHE_PREFIX = "pulseguard:dash:ws:";
    private static final Duration CACHE_TTL = Duration.ofSeconds(15);
    private static final TypeReference<List<MonitorSummaryDto>> SUMMARY_LIST_TYPE = new TypeReference<>() {};

    private final StringRedisTemplate redisTemplate;
    private final JsonMapper jsonMapper;

    public MonitorCacheHelper(StringRedisTemplate redisTemplate, JsonMapper jsonMapper) {
        this.redisTemplate = redisTemplate;
        this.jsonMapper = jsonMapper;
    }

    public static String cacheKey(UUID workspaceId, UUID personalOwnerUserId) {
        return personalOwnerUserId != null
                ? "pulseguard:dash:" + personalOwnerUserId
                : CACHE_PREFIX + workspaceId;
    }

    public List<MonitorSummaryDto> read(String key) {
        ValueOperations<String, String> ops = redisTemplate == null ? null : redisTemplate.opsForValue();
        if (ops == null || key == null) return null;
        try {
            String raw = ops.get(key);
            return raw == null || raw.isBlank() ? null : jsonMapper.readValue(raw, SUMMARY_LIST_TYPE);
        } catch (DataAccessException | JacksonException ex) {
            return null;
        }
    }

    public void write(String key, List<MonitorSummaryDto> summaries) {
        ValueOperations<String, String> ops = redisTemplate == null ? null : redisTemplate.opsForValue();
        if (ops == null || key == null) return;
        try {
            ops.set(key, jsonMapper.writeValueAsString(summaries), CACHE_TTL);
        } catch (DataAccessException | JacksonException ignored) {
        }
    }

    public void evict(UUID workspaceId, UUID userId) {
        if (redisTemplate == null) return;
        try {
            if (workspaceId != null) redisTemplate.delete(CACHE_PREFIX + workspaceId);
            if (userId != null) redisTemplate.delete("pulseguard:dash:" + userId);
        } catch (DataAccessException ignored) {
        }
    }
}
