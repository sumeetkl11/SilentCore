-- V4: User BYOK and sessions metadata migration
-- References: V1__core_auth_and_monitors.sql, V2__checks_baselines_and_incidents.sql, V3__alerts_ai_and_pgvector.sql

-- Add encrypted Gemini API key and mask to users table
ALTER TABLE users ADD COLUMN encrypted_gemini_api_key BYTEA NULL;
ALTER TABLE users ADD COLUMN gemini_key_mask VARCHAR(20) NULL;

-- Add session metadata to refresh_sessions table
ALTER TABLE refresh_sessions ADD COLUMN user_agent VARCHAR(255) NULL;
ALTER TABLE refresh_sessions ADD COLUMN ip_summary VARCHAR(64) NULL;
ALTER TABLE refresh_sessions ADD COLUMN last_used_at TIMESTAMPTZ NULL;

-- Expand chk_ai_usage_operation_type to include ASSISTANT_CHAT
ALTER TABLE ai_usage_logs DROP CONSTRAINT chk_ai_usage_operation_type;
ALTER TABLE ai_usage_logs ADD CONSTRAINT chk_ai_usage_operation_type CHECK (
    operation_type IN ('DRIFT_EXPLAIN', 'INCIDENT_EMBED', 'SIMILARITY_QUERY', 'ASSISTANT_CHAT')
);
