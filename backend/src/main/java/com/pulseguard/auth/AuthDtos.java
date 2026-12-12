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

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record LogoutRequest(@NotBlank String refreshToken) {
    }

    public record UserDto(
            UUID id,
            String email,
            String displayName,
            int monitorQuota,
            Instant createdAt
    ) {
        public static UserDto from(UserEntity entity) {
            return new UserDto(
                    entity.getId(),
                    entity.getEmail(),
                    entity.getDisplayName(),
                    entity.getMonitorQuota(),
                    entity.getCreatedAt()
            );
        }
    }

    public record AuthSessionDto(
            String accessToken,
            String refreshToken,
            long expiresInSeconds,
            UserDto user
    ) {
    }

    public record RefreshResponseDto(
            String accessToken,
            String refreshToken,
            long expiresInSeconds
    ) {
    }
}
