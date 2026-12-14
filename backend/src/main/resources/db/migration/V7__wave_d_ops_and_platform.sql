ALTER TABLE workspaces
    ADD COLUMN public_slug VARCHAR(64) NULL,
    ADD COLUMN status_page_enabled BOOLEAN NOT NULL DEFAULT false;

CREATE UNIQUE INDEX uq_workspaces_public_slug
    ON workspaces(public_slug) WHERE public_slug IS NOT NULL;

ALTER TABLE monitors
    ADD COLUMN ssl_issuer VARCHAR(160) NULL,
    ADD COLUMN ssl_expires_at TIMESTAMPTZ NULL,
    ADD COLUMN journey_steps_json JSONB NULL;

ALTER TABLE check_results
    ADD COLUMN probe_region VARCHAR(32) NOT NULL DEFAULT 'PRIMARY';

CREATE TABLE workspace_deploy_keys (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id UUID NOT NULL REFERENCES workspaces(id) ON DELETE CASCADE,
    label VARCHAR(80) NOT NULL,
    key_prefix VARCHAR(16) NOT NULL,
    token_hash CHAR(64) NOT NULL UNIQUE,
    created_by_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    last_used_at TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_workspace_deploy_keys_ws ON workspace_deploy_keys(workspace_id);
