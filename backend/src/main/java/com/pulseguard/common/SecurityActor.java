package com.pulseguard.common;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

public final class SecurityActor {

    private SecurityActor() {
    }

    public static UUID currentUserId(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null || jwt.getSubject().isBlank()) {
            throw new PulseGuardException(
                    PulseGuardException.ErrorCode.INVALID_CREDENTIALS,
                    "Missing authenticated user subject");
        }
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException ex) {
            throw new PulseGuardException(
                    PulseGuardException.ErrorCode.INVALID_CREDENTIALS,
                    "Malformed authenticated user subject");
        }
    }
}
