package com.pulseguard.common;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final HttpHeaders PROBLEM_HEADERS = createProblemHeaders();

    private static HttpHeaders createProblemHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return headers;
    }

    @ExceptionHandler(PulseGuardException.class)
    public ResponseEntity<ProblemDetail> handlePulseGuard(PulseGuardException ex) {
        PulseGuardException.ErrorCode code = ex.getErrorCode();
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(code.status(), ex.getMessage());
        problem.setType(URI.create("urn:pulseguard:error:" + code.name().toLowerCase(Locale.ROOT)));
        problem.setTitle(code.defaultTitle());
        problem.setProperty("errorCode", code.name());
        if (!ex.getFieldErrors().isEmpty()) {
            problem.setProperty("fieldErrors", ex.getFieldErrors());
        }
        return new ResponseEntity<>(problem, PROBLEM_HEADERS, code.status());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError err : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(err.getField(), err.getDefaultMessage() == null ? "invalid" : err.getDefaultMessage());
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request validation failed");
        problem.setType(URI.create("urn:pulseguard:error:validation_failed"));
        problem.setTitle("Validation failed");
        problem.setProperty("errorCode", PulseGuardException.ErrorCode.VALIDATION_FAILED.name());
        problem.setProperty("fieldErrors", fieldErrors);
        return new ResponseEntity<>(problem, PROBLEM_HEADERS, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex) {
        return buildSimple(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Access denied", ex.getMessage());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException ex) {
        return buildSimple(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Authentication failed", ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException ex) {
        return buildSimple(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid request", ex.getMessage());
    }

    private ResponseEntity<ProblemDetail> buildSimple(HttpStatus status, String errorCode, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("urn:pulseguard:error:" + errorCode.toLowerCase(Locale.ROOT)));
        problem.setTitle(title);
        problem.setProperty("errorCode", errorCode);
        return new ResponseEntity<>(problem, PROBLEM_HEADERS, status);
    }
}
