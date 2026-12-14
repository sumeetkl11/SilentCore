package com.pulseguard.auth;

import com.pulseguard.common.PulseGuardException.ErrorCode;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final String KEY_PREFIX = "pulseguard:arl:ip:";
    private static final Duration WINDOW = Duration.ofSeconds(60);
    private static final Set<String> GUARDED_PATHS = Set.of(
            "/api/v1/auth/login", "/api/v1/auth/register",
            "/api/v1/auth/refresh", "/api/v1/auth/forgot-password");

    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final JsonMapper jsonMapper;
    private final int maxRequestsPerMinute;

    public AuthRateLimitFilter(
            ObjectProvider<StringRedisTemplate> redisProvider, JsonMapper jsonMapper,
            @Value("${pulseguard.rate-limit.auth-per-minute:20}") int maxRequestsPerMinute) {
        this.redisProvider = redisProvider;
        this.jsonMapper = jsonMapper;
        this.maxRequestsPerMinute = Math.max(1, maxRequestsPerMinute);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest req) {
        return !"POST".equalsIgnoreCase(req.getMethod())
                || req.getRequestURI() == null || !GUARDED_PATHS.contains(req.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis != null && isRateLimited(redis, extractClientIp(req))) {
            res.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            res.setCharacterEncoding(StandardCharsets.UTF_8.name());
            res.setHeader(HttpHeaders.RETRY_AFTER, "60");
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("type", "urn:pulseguard:error:" + ErrorCode.RATE_LIMITED.name().toLowerCase(Locale.ROOT));
            body.put("title", ErrorCode.RATE_LIMITED.defaultTitle());
            body.put("status", HttpStatus.TOO_MANY_REQUESTS.value());
            body.put("detail", "Authentication rate limit exceeded (" + maxRequestsPerMinute + " per minute)");
            body.put("errorCode", ErrorCode.RATE_LIMITED.name());
            if (!req.getRequestURI().isBlank()) body.put("instance", req.getRequestURI());
            res.getWriter().write(jsonMapper.writeValueAsString(body));
            return;
        }
        chain.doFilter(req, res);
    }

    private boolean isRateLimited(StringRedisTemplate redis, String clientIp) {
        try {
            var ops = redis.opsForValue();
            if (ops == null) return false;
            String key = KEY_PREFIX + clientIp;
            Long count = ops.increment(key);
            if (count != null && count == 1L) redis.expire(key, WINDOW);
            return count != null && count > maxRequestsPerMinute;
        } catch (DataAccessException ignored) {
            return false;
        }
    }

    private static String extractClientIp(HttpServletRequest req) {
        String xff = req.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            String first = (xff.contains(",") ? xff.substring(0, xff.indexOf(',')) : xff).trim();
            if (!first.isEmpty()) return first.length() > 64 ? first.substring(0, 64) : first;
        }
        return (req.getRemoteAddr() == null || req.getRemoteAddr().isBlank()) ? "unknown" : req.getRemoteAddr().trim();
    }
}
