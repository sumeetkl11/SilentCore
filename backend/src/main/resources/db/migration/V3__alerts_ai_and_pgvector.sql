CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE alert_channels (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    channel_type VARCHAR(16) NOT NULL,
    destination VARCHAR(512) NOT NULL,
    cooldown_minutes INTEGER NOT NULL DEFAULT 15,
    enabled BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_alert_channels_type CHECK (channel_type IN ('RESEND_EMAIL', 'WEBHOOK')),
    CONSTRAINT chk_alert_channels_cooldown CHECK (cooldown_minutes BETWEEN 5 AND 1440)
);

CREATE INDEX idx_alert_channels_user_enabled ON alert_channels(user_id, enabled);

CREATE TABLE alert_deliveries (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    incident_id UUID NOT NULL REFERENCES incidents(id) ON DELETE CASCADE,
    alert_channel_id UUID NOT NULL REFERENCES alert_channels(id) ON DELETE CASCADE,
    delivery_status VARCHAR(20) NOT NULL,
    detail VARCHAR(500) NULL,
    attempted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_alert_deliveries_status CHECK (
        delivery_status IN ('SENT', 'SUPPRESSED_COOLDOWN', 'FAILED', 'CIRCUIT_OPEN')
    )
);

CREATE INDEX idx_alert_deliveries_incident ON alert_deliveries(incident_id, attempted_at DESC);

CREATE TABLE ai_usage_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    incident_id UUID NULL REFERENCES incidents(id) ON DELETE SET NULL,
    operation_type VARCHAR(24) NOT NULL,
    model_name VARCHAR(64) NOT NULL,
    prompt_tokens INTEGER NOT NULL,
    completion_tokens INTEGER NOT NULL,
    latency_ms INTEGER NOT NULL,
    cache_hit BOOLEAN NOT NULL DEFAULT false,
    estimated_cost_usd NUMERIC(10, 6) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_ai_usage_operation_type CHECK (
        operation_type IN ('DRIFT_EXPLAIN', 'INCIDENT_EMBED', 'SIMILARITY_QUERY')
    ),
    CONSTRAINT chk_ai_usage_prompt_tokens CHECK (prompt_tokens >= 0),
    CONSTRAINT chk_ai_usage_completion_tokens CHECK (completion_tokens >= 0),
    CONSTRAINT chk_ai_usage_latency_ms CHECK (latency_ms >= 0),
    CONSTRAINT chk_ai_usage_cost CHECK (estimated_cost_usd >= 0)
);

CREATE INDEX idx_ai_usage_logs_user_created ON ai_usage_logs(user_id, created_at DESC);

CREATE TABLE incident_memories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    incident_id UUID NOT NULL UNIQUE REFERENCES incidents(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    memory_text VARCHAR(3000) NOT NULL,
    embedding vector(768) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_incident_memories_text_len CHECK (char_length(memory_text) BETWEEN 10 AND 3000)
);

CREATE INDEX idx_incident_memories_user ON incident_memories(user_id);
CREATE INDEX idx_incident_memories_embedding_hnsw
    ON incident_memories USING hnsw (embedding vector_cosine_ops);
