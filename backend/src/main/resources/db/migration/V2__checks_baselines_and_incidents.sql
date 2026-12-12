CREATE TABLE check_results (
    id BIGSERIAL PRIMARY KEY,
    monitor_id UUID NOT NULL REFERENCES monitors(id) ON DELETE CASCADE,
    status_code INTEGER NULL,
    latency_ms INTEGER NOT NULL,
    outcome VARCHAR(24) NOT NULL,
    drift_severity VARCHAR(16) NOT NULL DEFAULT 'NONE',
    error_code VARCHAR(64) NULL,
    checked_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_check_results_status_code CHECK (status_code IS NULL OR status_code BETWEEN 100 AND 599),
    CONSTRAINT chk_check_results_latency_ms CHECK (latency_ms BETWEEN 0 AND 15000),
    CONSTRAINT chk_check_results_outcome CHECK (
        outcome IN (
            'SUCCESS',
            'DEGRADED_LATENCY',
            'HTTP_ERROR',
            'TIMEOUT',
            'NETWORK_ERROR',
            'SSRF_BLOCKED',
            'BODY_TOO_LARGE'
        )
    ),
    CONSTRAINT chk_check_results_drift_severity CHECK (
        drift_severity IN ('NONE', 'LEARNING', 'INFO', 'WARNING', 'BREAKING')
    )
);

CREATE INDEX idx_check_results_monitor_checked ON check_results(monitor_id, checked_at DESC);
CREATE INDEX idx_check_results_checked_at ON check_results(checked_at);

CREATE TABLE check_rollups (
    id BIGSERIAL PRIMARY KEY,
    monitor_id UUID NOT NULL REFERENCES monitors(id) ON DELETE CASCADE,
    bucket_hour TIMESTAMPTZ NOT NULL,
    total_checks INTEGER NOT NULL,
    success_checks INTEGER NOT NULL,
    p95_latency_ms INTEGER NOT NULL,
    CONSTRAINT uq_check_rollups_monitor_hour UNIQUE (monitor_id, bucket_hour),
    CONSTRAINT chk_check_rollups_total CHECK (total_checks >= 1),
    CONSTRAINT chk_check_rollups_success CHECK (success_checks >= 0 AND success_checks <= total_checks),
    CONSTRAINT chk_check_rollups_p95 CHECK (p95_latency_ms >= 0)
);

CREATE TABLE schema_baselines (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    monitor_id UUID NOT NULL REFERENCES monitors(id) ON DELETE CASCADE,
    version INTEGER NOT NULL,
    sample_count INTEGER NOT NULL,
    schema_ast JSONB NOT NULL,
    fingerprint_sha256 CHAR(64) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_schema_baselines_monitor_version UNIQUE (monitor_id, version),
    CONSTRAINT chk_schema_baselines_version CHECK (version >= 1),
    CONSTRAINT chk_schema_baselines_sample_count CHECK (sample_count BETWEEN 1 AND 5)
);

CREATE UNIQUE INDEX uq_schema_baselines_one_active
    ON schema_baselines(monitor_id)
    WHERE active = true;

CREATE TABLE incidents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    monitor_id UUID NOT NULL REFERENCES monitors(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    kind VARCHAR(24) NOT NULL,
    severity VARCHAR(16) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'OPEN',
    summary VARCHAR(280) NOT NULL,
    structural_diff JSONB NULL,
    candidate_schema_ast JSONB NULL,
    ai_explanation JSONB NULL,
    resolution_note VARCHAR(2000) NULL,
    opened_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    resolved_at TIMESTAMPTZ NULL,
    CONSTRAINT chk_incidents_kind CHECK (kind IN ('DOWNTIME', 'SCHEMA_DRIFT', 'SSL_EXPIRY')),
    CONSTRAINT chk_incidents_severity CHECK (severity IN ('INFO', 'WARNING', 'BREAKING', 'CRITICAL')),
    CONSTRAINT chk_incidents_status CHECK (status IN ('OPEN', 'ACKNOWLEDGED', 'RESOLVED')),
    CONSTRAINT chk_incidents_summary_len CHECK (char_length(summary) BETWEEN 5 AND 280)
);

CREATE INDEX idx_incidents_user_status ON incidents(user_id, status, opened_at DESC);
CREATE INDEX idx_incidents_monitor_open ON incidents(monitor_id, kind, status);
