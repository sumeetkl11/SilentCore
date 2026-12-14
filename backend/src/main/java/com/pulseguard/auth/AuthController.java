package com.pulseguard.auth;

import com.pulseguard.auth.AuthDtos.AuthSessionDto;
import com.pulseguard.auth.AuthDtos.LoginRequest;
import com.pulseguard.auth.AuthDtos.RefreshResponseDto;
import com.pulseguard.auth.AuthDtos.RegisterRequest;
import com.pulseguard.auth.AuthDtos.UserDto;
import com.pulseguard.auth.AuthService.IssuedSession;
import com.pulseguard.auth.AuthService.RotatedSession;
import com.pulseguard.common.SecurityActor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final RefreshCookieHelper cookieHelper;

    public AuthController(AuthService authService, RefreshCookieHelper cookieHelper) {
        this.authService = authService;
        this.cookieHelper = cookieHelper;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthSessionDto> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest) {
        IssuedSession issued = authService.registerWithCookie(request, cookieHelper.extractMetadata(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, cookieHelper.buildRefreshCookie(issued.rawRefreshToken()).toString())
                .body(issued.session());
    }

    @PostMapping("/login")
    public ResponseEntity<AuthSessionDto> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest) {
        IssuedSession issued = authService.loginWithCookie(request, cookieHelper.extractMetadata(httpRequest));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookieHelper.buildRefreshCookie(issued.rawRefreshToken()).toString())
                .body(issued.session());
    }

    @PostMapping("/refresh")
    public ResponseEntity<RefreshResponseDto> refresh(HttpServletRequest httpRequest) {
        cookieHelper.assertValidOrigin(httpRequest);
        String rawRefreshToken = cookieHelper.extractRefreshCookie(httpRequest);
        RotatedSession rotated = authService.refresh(rawRefreshToken, cookieHelper.extractMetadata(httpRequest));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookieHelper.buildRefreshCookie(rotated.rawRefreshToken()).toString())
                .body(rotated.response());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest httpRequest) {
        cookieHelper.assertValidOrigin(httpRequest);
        authService.logout(cookieHelper.extractRefreshCookie(httpRequest));
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookieHelper.buildClearCookie().toString())
                .build();
    }

    @GetMapping("/me")
    public UserDto me(@AuthenticationPrincipal Jwt jwt) {
        return authService.currentUser(SecurityActor.currentUserId(jwt));
    }
}
