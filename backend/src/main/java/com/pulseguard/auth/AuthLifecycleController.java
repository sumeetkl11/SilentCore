package com.pulseguard.auth;

import com.pulseguard.auth.AuthDtos.ForgotPasswordRequest;
import com.pulseguard.auth.AuthDtos.OAuthProvidersDto;
import com.pulseguard.auth.AuthDtos.RecoveryCodeDto;
import com.pulseguard.auth.AuthDtos.RecoveryResetRequest;
import com.pulseguard.auth.AuthDtos.ResetPasswordRequest;
import com.pulseguard.auth.AuthDtos.VerifyEmailRequest;
import com.pulseguard.common.SecurityActor;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthLifecycleController {

    private final PasswordResetAndVerifyService lifecycleService;
    private final RecoveryCodeService recoveryCodeService;
    private final ObjectProvider<ClientRegistrationRepository> clientRegistrationProvider;
    private final boolean oauth2Enabled;

    public AuthLifecycleController(
            PasswordResetAndVerifyService lifecycleService,
            RecoveryCodeService recoveryCodeService,
            ObjectProvider<ClientRegistrationRepository> clientRegistrationProvider,
            @Value("${pulseguard.oauth2.enabled:false}") boolean oauth2Enabled) {
        this.lifecycleService = lifecycleService;
        this.recoveryCodeService = recoveryCodeService;
        this.clientRegistrationProvider = clientRegistrationProvider;
        this.oauth2Enabled = oauth2Enabled;
    }

    @PostMapping("/verify-email")
    public ResponseEntity<Void> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        lifecycleService.verifyEmail(request.token());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/verify-email/resend")
    public ResponseEntity<Void> resendVerification(@AuthenticationPrincipal Jwt jwt) {
        lifecycleService.issueVerificationEmail(SecurityActor.currentUserId(jwt));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Void> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        lifecycleService.requestPasswordReset(request.email());
        return ResponseEntity.ok().build();
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        lifecycleService.confirmPasswordReset(request.token(), request.newPassword());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/recovery-code")
    public RecoveryCodeDto generateRecoveryCode(@AuthenticationPrincipal Jwt jwt) {
        return new RecoveryCodeDto(recoveryCodeService.generateRecoveryCode(SecurityActor.currentUserId(jwt)));
    }

    @PostMapping("/recovery-code/reset")
    public ResponseEntity<Void> resetWithRecoveryCode(@Valid @RequestBody RecoveryResetRequest request) {
        recoveryCodeService.resetPasswordWithRecoveryCode(
                request.email(), request.recoveryCode(), request.newPassword());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/oauth2/providers")
    public OAuthProvidersDto oauth2Providers() {
        if (!oauth2Enabled) {
            return new OAuthProvidersDto(false, false);
        }
        ClientRegistrationRepository repo = clientRegistrationProvider.getIfAvailable();
        if (repo == null) {
            return new OAuthProvidersDto(false, false);
        }
        return new OAuthProvidersDto(
                repo.findByRegistrationId("google") != null,
                repo.findByRegistrationId("github") != null);
    }
}
