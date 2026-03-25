ALTER TABLE users
    ADD COLUMN is_deleted BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE users
SET is_deleted = FALSE
WHERE is_deleted IS NULL;

CREATE INDEX idx_users_is_deleted ON users (is_deleted);
CREATE INDEX idx_users_tenant_role_deleted ON users (tenant_id, role, is_deleted);
