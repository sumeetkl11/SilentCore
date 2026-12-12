package com.pulseguard.alert;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.UUID;

/**
 * Atomic Redis SET NX EX cooldown gate that fails open if Redis is unavailable.
 */
@Service
public class CooldownService {

    private static final Logger log = LoggerFactory.getLogger(CooldownService.class);
    private static final String KEY_PREFIX = "pulseguard:cooldown:";

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    public CooldownService(ObjectProvider<StringRedisTemplate> redisTemplateProvider) {
        this.redisTemplateProvider = redisTemplateProvider;
    }

    public boolean tryAcquire(UUID monitorId, String kind, int cooldownSeconds) {
        if (monitorId == null || kind == null || kind.isBlank()) {
            return true;
        }
        StringRedisTemplate redis = redisTemplateProvider != null ? redisTemplateProvider.getIfAvailable() : null;
        ValueOperations<String, String> ops = redis == null ? null : redis.opsForValue();
        if (ops == null) {
            return true;
        }
        String key = KEY_PREFIX + monitorId + ":" + kind;
        long ttlSeconds = Math.max(1L, cooldownSeconds);
        try {
            Boolean acquired = ops.setIfAbsent(key, "1", Duration.ofSeconds(ttlSeconds));
            return acquired == null || acquired;
        } catch (DataAccessException ex) {
            log.warn("Redis cooldown check failed open for key {}", key, ex);
            return true;
        }
    }
}
