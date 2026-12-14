package com.pulseguard.auth;

import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.time.Duration;

/**
 * Issues and clears the HttpOnly pg_refresh cookie and enforces Origin checks on cookie-bearing auth POSTs.
 */
@Component
public class RefreshCookieHelper {

    public static final String COOKIE_NAME = "pg_refresh";
    private static final String COOKIE_PATH = "/api/v1/auth";

    private final boolean cookieSecure;
    private final long refreshTtlDays;
    private final String allowedOrigin;

    public record RequestMetadata(String userAgent, String ipSummary) {
        public static final RequestMetadata EMPTY = new RequestMetadata(null, null);
    }

    public RefreshCookieHelper(
            @Value("${pulseguard.cookie.secure:false}") boolean cookieSecure,
            @Value("${pulseguard.jwt.refresh-ttl-days:7}") long refreshTtlDays,
            @Value("${pulseguard.cors.allowed-origin:http://localhost:5173}") String allowedOrigin) {
        this.cookieSecure = cookieSecure;
        this.refreshTtlDays = refreshTtlDays;
        this.allowedOrigin = normalizeOrigin(allowedOrigin);
    }

    public ResponseCookie buildRefreshCookie(String rawToken) {
        return ResponseCookie.from(COOKIE_NAME, rawToken)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path(COOKIE_PATH)
                .maxAge(Duration.ofDays(refreshTtlDays))
                .build();
    }

    public ResponseCookie buildClearCookie() {
        return ResponseCookie.from(COOKIE_NAME, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path(COOKIE_PATH)
                .maxAge(0)
                .build();
    }

    public String extractRefreshCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (COOKIE_NAME.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
    }

    public void assertValidOrigin(HttpServletRequest request) {
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin != null && !origin.isBlank()) {
            if (!allowedOrigin.equalsIgnoreCase(normalizeOrigin(origin))) {
                throw new PulseGuardException(ErrorCode.ACCESS_DENIED, "Request origin is not allowed");
            }
            return;
        }
        String referer = request.getHeader(HttpHeaders.REFERER);
        if (referer != null && !referer.isBlank()) {
            String refererOrigin = extractOriginFromUrl(referer);
            if (refererOrigin == null || !allowedOrigin.equalsIgnoreCase(refererOrigin)) {
                throw new PulseGuardException(ErrorCode.ACCESS_DENIED, "Request referer origin is not allowed");
            }
        }
    }

    public RequestMetadata extractMetadata(HttpServletRequest request) {
        String ua = request.getHeader(HttpHeaders.USER_AGENT);
        String trimmedUa = (ua == null || ua.isBlank()) ? null : truncate(ua.trim(), 255);
        return new RequestMetadata(trimmedUa, summarizeIp(extractClientIp(request)));
    }

    private static String extractClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            int comma = xff.indexOf(',');
            String first = (comma >= 0 ? xff.substring(0, comma) : xff).trim();
            if (!first.isEmpty()) {
                return first;
            }
        }
        String remote = request.getRemoteAddr();
        return (remote == null || remote.isBlank()) ? null : remote.trim();
    }

    private static String summarizeIp(String ip) {
        if (ip == null || ip.isBlank()) {
            return null;
        }
        int lastDot = ip.lastIndexOf('.');
        if (lastDot > 0 && ip.indexOf(':') < 0) {
            return truncate(ip.substring(0, lastDot) + ".*", 64);
        }
        int colon = ip.indexOf(':');
        if (colon >= 0) {
            String[] groups = ip.split(":");
            String prefix = groups.length >= 3 ? groups[0] + ":" + groups[1] + ":" + groups[2] + "::*" : ip;
            return truncate(prefix, 64);
        }
        return truncate(ip, 64);
    }

    private static String extractOriginFromUrl(String url) {
        try {
            URI uri = URI.create(url.trim());
            if (uri.getScheme() == null || uri.getHost() == null) {
                return null;
            }
            int port = uri.getPort();
            return (uri.getScheme() + "://" + uri.getHost() + (port > 0 ? ":" + port : "")).toLowerCase();
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String normalizeOrigin(String origin) {
        String trimmed = origin == null ? "" : origin.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
