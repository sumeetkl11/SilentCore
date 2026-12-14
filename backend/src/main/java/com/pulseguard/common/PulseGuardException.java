package com.pulseguard.common;

import org.springframework.http.HttpStatus;

import java.util.Collections;
import java.util.Map;

public class PulseGuardException extends RuntimeException {

    public enum ErrorCode {
        NOT_FOUND(HttpStatus.NOT_FOUND, "Resource not found"),
        QUOTA_EXCEEDED(HttpStatus.UNPROCESSABLE_CONTENT, "Quota exceeded"),
        SSRF_BLOCKED(HttpStatus.UNPROCESSABLE_CONTENT, "Unsafe target URL blocked"),
        INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid credentials"),
        TOKEN_REUSED(HttpStatus.UNAUTHORIZED, "Refresh token reuse detected"),
        AI_DISABLED(HttpStatus.SERVICE_UNAVAILABLE, "AI analysis unavailable"),
        VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Validation failed"),
        CONFLICT(HttpStatus.CONFLICT, "Resource conflict"),
        ACCESS_DENIED(HttpStatus.FORBIDDEN, "Access denied"),
        RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "Rate limit exceeded");

        private final HttpStatus status;
        private final String defaultTitle;

        ErrorCode(HttpStatus status, String defaultTitle) {
            this.status = status;
            this.defaultTitle = defaultTitle;
        }

        public HttpStatus status() {
            return status;
        }

        public String defaultTitle() {
            return defaultTitle;
        }
    }

    private final ErrorCode errorCode;
    private final Map<String, String> fieldErrors;

    public PulseGuardException(ErrorCode errorCode, String detail) {
        this(errorCode, detail, Collections.emptyMap());
    }

    public PulseGuardException(ErrorCode errorCode, String detail, Map<String, String> fieldErrors) {
        super(detail);
        this.errorCode = errorCode;
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public PulseGuardException(ErrorCode errorCode, String detail, Throwable cause) {
        super(detail, cause);
        this.errorCode = errorCode;
        this.fieldErrors = Collections.emptyMap();
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
