package com.pulseguard.common;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserRateLimiterTest {

    @Test
    @SuppressWarnings("unchecked")
    void enforcesPerMinuteLimitSetsExpiryOnFirstHitAndThrowsRateLimited() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.increment(anyString())).thenReturn(1L, 2L, 3L);

        StaticListableBeanFactory bf = new StaticListableBeanFactory();
        bf.addBean("redis", redis);
        ObjectProvider<StringRedisTemplate> provider = bf.getBeanProvider(StringRedisTemplate.class);

        UserRateLimiter limiter = new UserRateLimiter(provider, 2);
        UUID userId = UUID.randomUUID();

        assertThatCode(() -> limiter.checkMutationLimit(userId)).doesNotThrowAnyException();
        verify(redis).expire("pulseguard:rl:" + userId, Duration.ofSeconds(60));
        assertThatCode(() -> limiter.checkMutationLimit(userId)).doesNotThrowAnyException();
        assertThatThrownBy(() -> limiter.checkMutationLimit(userId))
                .isInstanceOf(PulseGuardException.class)
                .satisfies(ex -> org.assertj.core.api.Assertions.assertThat(((PulseGuardException) ex).getErrorCode())
                        .isEqualTo(PulseGuardException.ErrorCode.RATE_LIMITED));
    }

    @Test
    @SuppressWarnings("unchecked")
    void failsOpenWhenRedisIsUnavailable() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.increment(any())).thenThrow(new RedisConnectionFailureException("Upstash unreachable"));

        StaticListableBeanFactory bf = new StaticListableBeanFactory();
        bf.addBean("redis", redis);
        UserRateLimiter limiter = new UserRateLimiter(bf.getBeanProvider(StringRedisTemplate.class), 2);

        assertThatCode(() -> limiter.checkMutationLimit(UUID.randomUUID())).doesNotThrowAnyException();
    }
}
