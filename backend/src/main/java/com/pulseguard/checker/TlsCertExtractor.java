package com.pulseguard.checker;

import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSession;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

public final class TlsCertExtractor {

    public record TlsInfo(Integer daysRemaining, String issuer, Instant expiresAt) {
        public static final TlsInfo EMPTY = new TlsInfo(null, null, null);
    }

    private TlsCertExtractor() {
    }

    public static TlsInfo extract(SSLSession session, Clock clock) {
        if (session == null) {
            return TlsInfo.EMPTY;
        }
        try {
            Certificate[] certs = session.getPeerCertificates();
            if (certs != null && certs.length > 0 && certs[0] instanceof X509Certificate cert) {
                Instant expiresAt = cert.getNotAfter().toInstant();
                int days = (int) Math.clamp(ChronoUnit.DAYS.between(clock.instant(), expiresAt), -3650L, 3650L);
                String rawIssuer = cert.getIssuerX500Principal() != null ? cert.getIssuerX500Principal().getName() : null;
                String issuer = (rawIssuer == null || rawIssuer.isBlank()) ? null
                        : (rawIssuer.length() <= 160 ? rawIssuer : rawIssuer.substring(0, 160));
                return new TlsInfo(days, issuer, expiresAt);
            }
        } catch (SSLPeerUnverifiedException ignored) {
            return TlsInfo.EMPTY;
        }
        return TlsInfo.EMPTY;
    }
}
