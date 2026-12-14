package com.pulseguard.common;

import org.slf4j.Logger;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Shared bounded event-dedup LRU map and dashboard Redis cache eviction helpers for Kafka consumers.
 */
public final class ConsumerSupport {

    private static final String USER_CACHE_PREFIX = "pulseguard:dash:";
    private static final String WORKSPACE_CACHE_PREFIX = "pulseguard:dash:ws:";

    private ConsumerSupport() {
    }

    public static Map<UUID, Boolean> newBoundedEventDedupMap(int maxEntries) {
        int limit = Math.max(16, maxEntries);
        return Collections.synchronizedMap(new LinkedHashMap<>(256, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<UUID, Boolean> eldest) {
                return size() > limit;
            }
        });
    }

    public static void evictDashboardCache(
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            UUID workspaceId,
            UUID userId,
            Logger log) {
        if (redisTemplateProvider == null) {
            return;
        }
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            if (workspaceId != null) {
                redis.delete(WORKSPACE_CACHE_PREFIX + workspaceId);
            }
            if (userId != null) {
                redis.delete(USER_CACHE_PREFIX + userId);
            }
        } catch (DataAccessException ex) {
            log.warn("Failed to evict dashboard cache for user {}", userId, ex);
        }
    }
}
