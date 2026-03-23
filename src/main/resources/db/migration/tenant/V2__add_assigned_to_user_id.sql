ALTER TABLE leave_requests
    ADD COLUMN assigned_to_user_id CHAR(36) NULL AFTER user_id;

UPDATE leave_requests
SET assigned_to_user_id = user_id
WHERE assigned_to_user_id IS NULL;

ALTER TABLE leave_requests
    MODIFY COLUMN assigned_to_user_id CHAR(36) NOT NULL;

CREATE INDEX idx_leave_requests_assigned_to_user_id ON leave_requests (assigned_to_user_id);
