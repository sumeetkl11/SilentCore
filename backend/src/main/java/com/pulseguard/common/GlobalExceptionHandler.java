package com.pulseguard.common;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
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
    public ResponseEntity<ProblemDetail> handlePulseGuard(PulseGuardException ex, HttpServletRequest request) {
        PulseGuardException.ErrorCode code = ex.getErrorCode();
        ProblemDetail problem = buildProblem(
                code.status(), code.name(), code.defaultTitle(), ex.getMessage(), request);
        if (!ex.getFieldErrors().isEmpty()) {
            problem.setProperty("fieldErrors", ex.getFieldErrors());
        }
        HttpHeaders headers = PROBLEM_HEADERS;
        if (code == PulseGuardException.ErrorCode.RATE_LIMITED) {
            headers = new HttpHeaders();
            headers.putAll(PROBLEM_HEADERS);
            headers.set(HttpHeaders.RETRY_AFTER, "60");
        }
        return new ResponseEntity<>(problem, headers, code.status());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError err : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(
                    err.getField(),
                    err.getDefaultMessage() == null ? "invalid" : err.getDefaultMessage());
        }
        ProblemDetail problem = buildProblem(
                HttpStatus.BAD_REQUEST,
                PulseGuardException.ErrorCode.VALIDATION_FAILED.name(),
                "Validation failed",
                "Request validation failed",
                extractServletRequest(request));
        problem.setProperty("fieldErrors", fieldErrors);
        return new ResponseEntity<>(problem, PROBLEM_HEADERS, HttpStatus.BAD_REQUEST);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        ProblemDetail problem = buildProblem(
                HttpStatus.BAD_REQUEST,
                PulseGuardException.ErrorCode.VALIDATION_FAILED.name(),
                "Validation failed",
                "Malformed JSON request body",
                extractServletRequest(request));
        return new ResponseEntity<>(problem, PROBLEM_HEADERS, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolation(
            ConstraintViolationException ex,
            HttpServletRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        ex.getConstraintViolations().forEach(v ->
                fieldErrors.putIfAbsent(v.getPropertyPath().toString(), v.getMessage()));
        ProblemDetail problem = buildProblem(
                HttpStatus.BAD_REQUEST,
                PulseGuardException.ErrorCode.VALIDATION_FAILED.name(),
                "Validation failed",
                "Request parameter validation failed",
                request);
        problem.setProperty("fieldErrors", fieldErrors);
        return new ResponseEntity<>(problem, PROBLEM_HEADERS, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> handleDataIntegrity(
            DataIntegrityViolationException ex,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .headers(PROBLEM_HEADERS)
                .body(buildProblem(
                        HttpStatus.CONFLICT,
                        PulseGuardException.ErrorCode.CONFLICT.name(),
                        "Resource conflict",
                        "Request conflicts with an existing resource",
                        request));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(
            AccessDeniedException ex,
            HttpServletRequest request) {
        return new ResponseEntity<>(
                buildProblem(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Access denied", ex.getMessage(), request),
                PROBLEM_HEADERS,
                HttpStatus.FORBIDDEN);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuthentication(
            AuthenticationException ex,
            HttpServletRequest request) {
        return new ResponseEntity<>(
                buildProblem(
                        HttpStatus.UNAUTHORIZED,
                        PulseGuardException.ErrorCode.INVALID_CREDENTIALS.name(),
                        "Authentication failed",
                        ex.getMessage(),
                        request),
                PROBLEM_HEADERS,
                HttpStatus.UNAUTHORIZED);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ProblemDetail> handleIllegalArgument(
            IllegalArgumentException ex,
            HttpServletRequest request) {
        return new ResponseEntity<>(
                buildProblem(
                        HttpStatus.BAD_REQUEST,
                        PulseGuardException.ErrorCode.VALIDATION_FAILED.name(),
                        "Invalid request",
                        ex.getMessage(),
                        request),
                PROBLEM_HEADERS,
                HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex, HttpServletRequest request) {
        return new ResponseEntity<>(
                buildProblem(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "INTERNAL_ERROR",
                        "Internal server error",
                        "An unexpected server error occurred",
                        request),
                PROBLEM_HEADERS,
                HttpStatus.INTERNAL_SERVER_ERROR);
    }

    private static ProblemDetail buildProblem(
            HttpStatus status,
            String errorCode,
            String title,
            String detail,
            HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("urn:pulseguard:error:" + errorCode.toLowerCase(Locale.ROOT)));
        problem.setTitle(title);
        problem.setProperty("errorCode", errorCode);
        if (request != null && request.getRequestURI() != null && !request.getRequestURI().isBlank()) {
            problem.setInstance(URI.create(request.getRequestURI()));
        }
        return problem;
    }

    private static HttpServletRequest extractServletRequest(WebRequest request) {
        return request instanceof ServletWebRequest swr ? swr.getRequest() : null;
    }
}
