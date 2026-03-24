ALTER TABLE users
    ADD COLUMN joining_date DATE NULL AFTER designation;

UPDATE users
SET joining_date = DATE(created_at)
WHERE joining_date IS NULL;

ALTER TABLE users
    MODIFY COLUMN joining_date DATE NOT NULL;

CREATE INDEX idx_users_joining_date ON users (joining_date);
