ALTER TABLE leave_requests
    MODIFY COLUMN user_id VARCHAR(64) NOT NULL;

ALTER TABLE leave_requests
    MODIFY COLUMN assigned_to_user_id VARCHAR(64) NOT NULL;
