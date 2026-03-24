CREATE TABLE IF NOT EXISTS attendance (
    id CHAR(36) NOT NULL PRIMARY KEY,
    user_id VARCHAR(64) NOT NULL,
    date DATE NOT NULL,
    clock_in_time DATETIME NOT NULL,
    clock_out_time DATETIME NULL,
    worked_hours DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uq_attendance_user_date UNIQUE (user_id, date),
    CONSTRAINT chk_attendance_status CHECK (status IN ('PRESENT', 'HALF_DAY'))
);

CREATE INDEX idx_attendance_date ON attendance (date);
CREATE INDEX idx_attendance_user_id ON attendance (user_id);

CREATE TABLE IF NOT EXISTS leave_types (
    id CHAR(36) NOT NULL PRIMARY KEY,
    tenant_id CHAR(36) NOT NULL,
    name VARCHAR(100) NOT NULL,
    annual_limit INT NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uq_leave_type_name UNIQUE (name),
    CONSTRAINT chk_leave_type_annual_limit CHECK (annual_limit >= 0)
);

CREATE TABLE IF NOT EXISTS leave_balance (
    id CHAR(36) NOT NULL PRIMARY KEY,
    user_id VARCHAR(64) NOT NULL,
    leave_type_id CHAR(36) NOT NULL,
    total INT NOT NULL,
    used INT NOT NULL DEFAULT 0,
    remaining INT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uq_leave_balance_user_type UNIQUE (user_id, leave_type_id),
    CONSTRAINT fk_leave_balance_type FOREIGN KEY (leave_type_id) REFERENCES leave_types (id) ON DELETE CASCADE,
    CONSTRAINT chk_leave_balance_total CHECK (total >= 0),
    CONSTRAINT chk_leave_balance_used CHECK (used >= 0),
    CONSTRAINT chk_leave_balance_remaining CHECK (remaining >= 0)
);

CREATE INDEX idx_leave_balance_user_id ON leave_balance (user_id);
CREATE INDEX idx_leave_balance_leave_type_id ON leave_balance (leave_type_id);

ALTER TABLE leave_requests
    ADD COLUMN leave_type_id CHAR(36) NULL AFTER assigned_to_user_id;

ALTER TABLE leave_requests
    ADD COLUMN days_requested INT NOT NULL DEFAULT 1 AFTER to_date;

UPDATE leave_requests
SET days_requested = GREATEST(DATEDIFF(to_date, from_date) + 1, 1);

CREATE INDEX idx_leave_requests_leave_type_id ON leave_requests (leave_type_id);

ALTER TABLE leave_requests
    ADD CONSTRAINT fk_leave_requests_leave_type FOREIGN KEY (leave_type_id) REFERENCES leave_types (id);
