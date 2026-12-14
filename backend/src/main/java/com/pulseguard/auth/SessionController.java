package com.pulseguard.auth;

import com.pulseguard.auth.AuthDtos.DeleteAccountRequest;
import com.pulseguard.auth.AuthDtos.SessionDto;
import com.pulseguard.common.SecurityActor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
public class SessionController {

    private final AuthService authService;
    private final RefreshCookieHelper cookieHelper;

    public SessionController(AuthService authService, RefreshCookieHelper cookieHelper) {
        this.authService = authService;
        this.cookieHelper = cookieHelper;
    }

    @GetMapping("/sessions")
    public List<SessionDto> listSessions(
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest) {
        return authService.listActiveSessions(
                SecurityActor.currentUserId(jwt),
                cookieHelper.extractRefreshCookie(httpRequest));
    }

    @DeleteMapping("/sessions/{id}")
    public ResponseEntity<Void> revokeSession(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            HttpServletRequest httpRequest) {
        boolean revokedCurrent = authService.revokeSession(
                SecurityActor.currentUserId(jwt),
                id,
                cookieHelper.extractRefreshCookie(httpRequest));
        ResponseEntity.HeadersBuilder<?> builder = ResponseEntity.noContent();
        if (revokedCurrent) {
            builder.header(HttpHeaders.SET_COOKIE, cookieHelper.buildClearCookie().toString());
        }
        return builder.build();
    }

    @PostMapping("/sessions/revoke-all")
    public ResponseEntity<Void> revokeAllSessions(@AuthenticationPrincipal Jwt jwt) {
        authService.revokeAllSessions(SecurityActor.currentUserId(jwt));
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookieHelper.buildClearCookie().toString())
                .build();
    }

    @PostMapping("/account/delete")
    public ResponseEntity<Void> deleteAccount(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody DeleteAccountRequest request) {
        authService.deleteAccount(SecurityActor.currentUserId(jwt), request.currentPassword(), request.confirmEmail());
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookieHelper.buildClearCookie().toString())
                .build();
    }
}
