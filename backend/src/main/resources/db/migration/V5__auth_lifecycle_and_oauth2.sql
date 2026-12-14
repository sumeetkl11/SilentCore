ALTER TABLE users
    ALTER COLUMN password_hash DROP NOT NULL,
    ADD COLUMN email_verified_at TIMESTAMPTZ NULL,
    ADD COLUMN oauth_provider VARCHAR(20) NULL,
    ADD COLUMN oauth_subject VARCHAR(128) NULL,
    ADD COLUMN recovery_code_hash CHAR(64) NULL;

CREATE UNIQUE INDEX uq_users_oauth_identity
    ON users(oauth_provider, oauth_subject)
    WHERE oauth_provider IS NOT NULL;

CREATE TABLE auth_action_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    purpose VARCHAR(24) NOT NULL CHECK (purpose IN ('VERIFY_EMAIL', 'RESET_PASSWORD')),
    token_hash CHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_auth_action_tokens_user_purpose
    ON auth_action_tokens(user_id, purpose);
