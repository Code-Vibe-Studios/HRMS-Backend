ALTER TABLE users
    ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE users
SET must_change_password = FALSE
WHERE must_change_password IS NULL;

CREATE INDEX idx_users_must_change_password ON users (must_change_password);
