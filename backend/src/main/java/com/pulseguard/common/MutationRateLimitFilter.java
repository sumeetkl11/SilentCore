package com.pulseguard.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.util.Set;

/**
 * Enforces FR-020 per-user mutation rate limiting after JWT authentication completes.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 10)
public class MutationRateLimitFilter extends OncePerRequestFilter {

    private static final Set<String> MUTATING_METHODS = Set.of("POST", "PUT", "DELETE");

    private final UserRateLimiter rateLimiter;
    private final HandlerExceptionResolver exceptionResolver;

    public MutationRateLimitFilter(
            UserRateLimiter rateLimiter,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        this.rateLimiter = rateLimiter;
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        if (MUTATING_METHODS.contains(request.getMethod())) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
                try {
                    rateLimiter.checkMutationLimit(SecurityActor.currentUserId(jwt));
                } catch (PulseGuardException ex) {
                    exceptionResolver.resolveException(request, response, null, ex);
                    return;
                }
            }
        }
        filterChain.doFilter(request, response);
    }
}
