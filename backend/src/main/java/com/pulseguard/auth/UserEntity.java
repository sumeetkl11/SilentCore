package com.pulseguard.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
public class UserEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Column(name = "password_hash", length = 120)
    private String passwordHash;

    @Column(name = "display_name", nullable = false, length = 80)
    private String displayName;

    @Column(name = "monitor_quota", nullable = false)
    private Integer monitorQuota = 25;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "encrypted_gemini_api_key")
    private byte[] encryptedGeminiApiKey;

    @Column(name = "gemini_key_mask", length = 20)
    private String geminiKeyMask;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Column(name = "oauth_provider", length = 20)
    private String oauthProvider;

    @Column(name = "oauth_subject", length = 128)
    private String oauthSubject;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "recovery_code_hash", length = 64)
    private String recoveryCodeHash;

    protected UserEntity() {
    }

    public UserEntity(String email, String passwordHash, String displayName, int monitorQuota, Instant createdAt) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.monitorQuota = monitorQuota;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Integer getMonitorQuota() {
        return monitorQuota;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public byte[] getEncryptedGeminiApiKey() {
        return encryptedGeminiApiKey == null ? null : encryptedGeminiApiKey.clone();
    }

    public String getGeminiKeyMask() {
        return geminiKeyMask;
    }

    public Instant getEmailVerifiedAt() {
        return emailVerifiedAt;
    }

    public String getOauthProvider() {
        return oauthProvider;
    }

    public String getOauthSubject() {
        return oauthSubject;
    }

    public String getRecoveryCodeHash() {
        return recoveryCodeHash;
    }

    public void updateGeminiApiKey(byte[] encryptedKey, String mask) {
        this.encryptedGeminiApiKey = encryptedKey == null ? null : encryptedKey.clone();
        this.geminiKeyMask = mask;
    }

    public void clearGeminiApiKey() {
        this.encryptedGeminiApiKey = null;
        this.geminiKeyMask = null;
    }

    public void markEmailVerified(Instant when) {
        if (this.emailVerifiedAt == null) {
            this.emailVerifiedAt = when;
        }
    }

    public void linkOAuth(String provider, String subject) {
        this.oauthProvider = provider;
        this.oauthSubject = subject;
    }

    public void updatePasswordHash(String encodedPassword) {
        this.passwordHash = encodedPassword;
    }

    public void updateRecoveryCodeHash(String sha256Hex) {
        this.recoveryCodeHash = sha256Hex;
    }
}
