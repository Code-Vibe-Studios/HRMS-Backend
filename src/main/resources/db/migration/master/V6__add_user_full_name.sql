ALTER TABLE users
    ADD COLUMN full_name VARCHAR(150) NULL AFTER email;

UPDATE users
SET full_name = COALESCE(NULLIF(TRIM(email), ''), id)
WHERE full_name IS NULL OR TRIM(full_name) = '';

ALTER TABLE users
    MODIFY COLUMN full_name VARCHAR(150) NOT NULL;

CREATE INDEX idx_users_tenant_deleted_full_name ON users (tenant_id, is_deleted, full_name);
