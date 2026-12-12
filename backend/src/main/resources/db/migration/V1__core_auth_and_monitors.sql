CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(120) NOT NULL,
    display_name VARCHAR(80) NOT NULL,
    monitor_quota INTEGER NOT NULL DEFAULT 25,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_users_email_len CHECK (char_length(email) BETWEEN 5 AND 254),
    CONSTRAINT chk_users_display_name_len CHECK (char_length(btrim(display_name)) BETWEEN 2 AND 80),
    CONSTRAINT chk_users_monitor_quota CHECK (monitor_quota BETWEEN 1 AND 100)
);

CREATE TABLE refresh_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash CHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_refresh_expires_after_created CHECK (expires_at > created_at)
);

CREATE INDEX idx_refresh_sessions_user_id ON refresh_sessions(user_id);

CREATE TABLE scheduler_settings (
    user_id UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    scheduler_enabled BOOLEAN NOT NULL DEFAULT true,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE monitors (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    target_url VARCHAR(2048) NOT NULL,
    http_method VARCHAR(10) NOT NULL,
    request_body TEXT NULL,
    encrypted_headers BYTEA NULL,
    header_names_preview JSONB NOT NULL DEFAULT '[]'::jsonb,
    preset_mode VARCHAR(20) NOT NULL DEFAULT 'STANDARD',
    interval_seconds INTEGER NOT NULL,
    degraded_latency_ms INTEGER NOT NULL DEFAULT 1500,
    timeout_ms INTEGER NOT NULL DEFAULT 8000,
    drift_detection_enabled BOOLEAN NOT NULL DEFAULT true,
    health_state VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    consecutive_failures INTEGER NOT NULL DEFAULT 0,
    ssl_days_remaining INTEGER NULL,
    paused BOOLEAN NOT NULL DEFAULT false,
    next_check_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    lease_until TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_monitors_name_len CHECK (char_length(btrim(name)) BETWEEN 2 AND 120),
    CONSTRAINT chk_monitors_target_url_len CHECK (char_length(target_url) BETWEEN 10 AND 2048),
    CONSTRAINT chk_monitors_http_method CHECK (http_method IN ('GET', 'POST')),
    CONSTRAINT chk_monitors_request_body CHECK (
        request_body IS NULL OR (http_method = 'POST' AND char_length(request_body) <= 16384)
    ),
    CONSTRAINT chk_monitors_preset_mode CHECK (preset_mode IN ('STANDARD', 'KEEP_ALIVE_10M')),
    CONSTRAINT chk_monitors_interval_seconds CHECK (interval_seconds BETWEEN 30 AND 86400),
    CONSTRAINT chk_monitors_degraded_latency CHECK (degraded_latency_ms BETWEEN 100 AND 9500),
    CONSTRAINT chk_monitors_timeout_ms CHECK (timeout_ms BETWEEN 500 AND 10000),
    CONSTRAINT chk_monitors_latency_lt_timeout CHECK (degraded_latency_ms < timeout_ms),
    CONSTRAINT chk_monitors_health_state CHECK (
        health_state IN ('UP', 'DEGRADED', 'CONFIRMED_DOWN', 'RECOVERED', 'PAUSED', 'PENDING')
    ),
    CONSTRAINT chk_monitors_consecutive_failures CHECK (consecutive_failures BETWEEN 0 AND 100000),
    CONSTRAINT chk_monitors_ssl_days CHECK (
        ssl_days_remaining IS NULL OR ssl_days_remaining BETWEEN -3650 AND 3650
    )
);

CREATE INDEX idx_monitors_user_next_check ON monitors(user_id, next_check_at);
CREATE INDEX idx_monitors_due_lease ON monitors(next_check_at, lease_until) WHERE paused = false;
