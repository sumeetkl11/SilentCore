package com.pulseguard.common;

import com.pulseguard.common.PulseGuardException.ErrorCode;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

/**
 * Per-user sliding/fixed 60s Redis mutation limiter guarding external target probing and write bursts.
 */
@Component
public class UserRateLimiter {

    private static final String KEY_PREFIX = "pulseguard:rl:";
    private static final Duration WINDOW = Duration.ofSeconds(60);

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final int maxMutationsPerMinute;

    public UserRateLimiter(
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            @Value("${pulseguard.rate-limit.mutations-per-minute:60}") int maxMutationsPerMinute) {
        this.redisTemplateProvider = redisTemplateProvider;
        this.maxMutationsPerMinute = Math.max(1, maxMutationsPerMinute);
    }

    public void checkMutationLimit(UUID userId) {
        if (userId == null) {
            return;
        }
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        String key = KEY_PREFIX + userId;
        try {
            var ops = redis.opsForValue();
            if (ops == null) {
                return;
            }
            Long count = ops.increment(key);
            if (count != null && count == 1L) {
                redis.expire(key, WINDOW);
            }
            if (count != null && count > maxMutationsPerMinute) {
                throw new PulseGuardException(
                        ErrorCode.RATE_LIMITED,
                        "Mutation rate limit exceeded (" + maxMutationsPerMinute + " per minute)");
            }
        } catch (DataAccessException ignored) {
            // Fail open when Upstash Redis is temporarily unavailable.
        }
    }
}
