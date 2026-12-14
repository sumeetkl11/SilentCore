package com.pulseguard.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Email @Size(min = 5, max = 254) String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(min = 2, max = 80) String displayName
    ) {
    }

    public record LoginRequest(
            @NotBlank @Email @Size(min = 5, max = 254) String email,
            @NotBlank @Size(min = 8, max = 72) String password
    ) {
    }

    public record UserDto(
            UUID id,
            String email,
            String displayName,
            int monitorQuota,
            boolean emailVerified,
            boolean hasPassword,
            String oauthProvider,
            Instant createdAt
    ) {
        public static UserDto from(UserEntity entity) {
            return new UserDto(
                    entity.getId(),
                    entity.getEmail(),
                    entity.getDisplayName(),
                    entity.getMonitorQuota(),
                    entity.getEmailVerifiedAt() != null,
                    entity.getPasswordHash() != null,
                    entity.getOauthProvider(),
                    entity.getCreatedAt()
            );
        }
    }

    public record AuthSessionDto(
            String accessToken,
            long expiresInSeconds,
            UserDto user
    ) {
    }

    public record RefreshResponseDto(
            String accessToken,
            long expiresInSeconds
    ) {
    }

    public record SessionDto(
            UUID id,
            String userAgent,
            String ipSummary,
            Instant createdAt,
            Instant lastUsedAt,
            Instant expiresAt,
            boolean current
    ) {
    }

    public record DeleteAccountRequest(
            @Size(max = 72) String currentPassword,
            @Size(max = 254) String confirmEmail
    ) {
    }

    public record ForgotPasswordRequest(
            @NotBlank @Email @Size(min = 5, max = 254) String email
    ) {
    }

    public record ResetPasswordRequest(
            @NotBlank @Size(min = 16, max = 256) String token,
            @NotBlank @Size(min = 8, max = 72) String newPassword
    ) {
    }

    public record VerifyEmailRequest(
            @NotBlank @Size(min = 16, max = 256) String token
    ) {
    }

    public record RecoveryCodeDto(String recoveryCode) {
    }

    public record RecoveryResetRequest(
            @NotBlank @Email @Size(min = 5, max = 254) String email,
            @NotBlank @Size(min = 8, max = 64) String recoveryCode,
            @NotBlank @Size(min = 8, max = 72) String newPassword
    ) {
    }

    public record OAuthProvidersDto(boolean google, boolean github) {
    }
}
