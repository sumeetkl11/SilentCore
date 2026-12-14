CREATE TABLE workspaces (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(80) NOT NULL,
    owner_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    personal BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE workspace_members (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id UUID NOT NULL REFERENCES workspaces(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role VARCHAR(16) NOT NULL CHECK (role IN ('OWNER', 'EDITOR', 'VIEWER')),
    joined_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_workspace_member UNIQUE (workspace_id, user_id)
);

CREATE INDEX idx_workspace_members_user_id ON workspace_members(user_id);

CREATE TABLE workspace_invites (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id UUID NOT NULL REFERENCES workspaces(id) ON DELETE CASCADE,
    invited_email VARCHAR(254) NOT NULL,
    role VARCHAR(16) NOT NULL CHECK (role IN ('EDITOR', 'VIEWER')),
    token_hash CHAR(64) NOT NULL UNIQUE,
    invited_by_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    accepted_at TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_workspace_invites_ws ON workspace_invites(workspace_id);

CREATE TABLE workspace_activity_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id UUID NOT NULL REFERENCES workspaces(id) ON DELETE CASCADE,
    actor_user_id UUID NULL REFERENCES users(id) ON DELETE SET NULL,
    action_type VARCHAR(40) NOT NULL,
    summary VARCHAR(280) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_workspace_activity_ws_time ON workspace_activity_logs(workspace_id, occurred_at DESC);

CREATE TABLE monitor_groups (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id UUID NOT NULL REFERENCES workspaces(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    stack_type VARCHAR(32) NOT NULL DEFAULT 'FULL_STACK',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_monitor_groups_ws ON monitor_groups(workspace_id);

ALTER TABLE monitors
    ADD COLUMN workspace_id UUID NULL REFERENCES workspaces(id) ON DELETE CASCADE,
    ADD COLUMN group_id UUID NULL REFERENCES monitor_groups(id) ON DELETE SET NULL,
    ADD COLUMN role_label VARCHAR(40) NULL;

ALTER TABLE incidents
    ADD COLUMN workspace_id UUID NULL REFERENCES workspaces(id) ON DELETE CASCADE;

ALTER TABLE alert_channels
    ADD COLUMN workspace_id UUID NULL REFERENCES workspaces(id) ON DELETE CASCADE;

ALTER TABLE incident_memories
    ADD COLUMN workspace_id UUID NULL REFERENCES workspaces(id) ON DELETE CASCADE;

ALTER TABLE scheduler_settings
    ADD COLUMN workspace_id UUID NULL REFERENCES workspaces(id) ON DELETE CASCADE;

-- Backfill one Personal workspace per existing user
INSERT INTO workspaces (id, name, owner_user_id, personal, created_at)
SELECT gen_random_uuid(), left(display_name, 68) || ' Personal', id, true, created_at
FROM users u
WHERE NOT EXISTS (
    SELECT 1 FROM workspaces w WHERE w.owner_user_id = u.id AND w.personal = true
);

INSERT INTO workspace_members (id, workspace_id, user_id, role, joined_at)
SELECT gen_random_uuid(), w.id, w.owner_user_id, 'OWNER', w.created_at
FROM workspaces w
WHERE w.personal = true
  AND NOT EXISTS (
      SELECT 1 FROM workspace_members m WHERE m.workspace_id = w.id AND m.user_id = w.owner_user_id
  );

UPDATE monitors m SET workspace_id = w.id
FROM workspaces w WHERE w.owner_user_id = m.user_id AND w.personal = true AND m.workspace_id IS NULL;

UPDATE incidents i SET workspace_id = w.id
FROM workspaces w WHERE w.owner_user_id = i.user_id AND w.personal = true AND i.workspace_id IS NULL;

UPDATE alert_channels ac SET workspace_id = w.id
FROM workspaces w WHERE w.owner_user_id = ac.user_id AND w.personal = true AND ac.workspace_id IS NULL;

UPDATE incident_memories im SET workspace_id = w.id
FROM workspaces w WHERE w.owner_user_id = im.user_id AND w.personal = true AND im.workspace_id IS NULL;

UPDATE scheduler_settings ss SET workspace_id = w.id
FROM workspaces w WHERE w.owner_user_id = ss.user_id AND w.personal = true AND ss.workspace_id IS NULL;

CREATE INDEX idx_monitors_workspace_id ON monitors(workspace_id);
CREATE INDEX idx_monitors_group_id ON monitors(group_id);
CREATE INDEX idx_incidents_workspace_id ON incidents(workspace_id);
CREATE INDEX idx_alert_channels_workspace_id ON alert_channels(workspace_id);
CREATE INDEX idx_incident_memories_workspace_id ON incident_memories(workspace_id);
CREATE INDEX idx_scheduler_settings_workspace_id ON scheduler_settings(workspace_id);
