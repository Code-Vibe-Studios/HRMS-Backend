CREATE TABLE IF NOT EXISTS leave_policies (
    id CHAR(36) NOT NULL PRIMARY KEY,
    tenant_id CHAR(36) NOT NULL,
    leave_type_id CHAR(36) NOT NULL,
    accrual_type VARCHAR(20) NOT NULL,
    accrual_rate INT NOT NULL,
    max_carry_forward INT NOT NULL DEFAULT 0,
    allow_negative BOOLEAN NOT NULL DEFAULT FALSE,
    probation_months INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uq_leave_policy_tenant_type UNIQUE (tenant_id, leave_type_id),
    CONSTRAINT fk_leave_policy_leave_type FOREIGN KEY (leave_type_id) REFERENCES leave_types (id) ON DELETE CASCADE,
    CONSTRAINT chk_leave_policy_accrual_type CHECK (accrual_type IN ('MONTHLY', 'YEARLY')),
    CONSTRAINT chk_leave_policy_accrual_rate CHECK (accrual_rate >= 0),
    CONSTRAINT chk_leave_policy_max_carry_forward CHECK (max_carry_forward >= 0),
    CONSTRAINT chk_leave_policy_probation_months CHECK (probation_months >= 0)
);

SET @leave_policy_leave_type_index_exists = (
    SELECT COUNT(*)
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'leave_policies'
      AND INDEX_NAME = 'idx_leave_policies_leave_type_id'
);

SET @create_leave_policy_leave_type_index_sql = IF(
    @leave_policy_leave_type_index_exists > 0,
    'SELECT 1',
    'CREATE INDEX idx_leave_policies_leave_type_id ON leave_policies (leave_type_id)'
);

PREPARE create_leave_policy_leave_type_index_stmt FROM @create_leave_policy_leave_type_index_sql;
EXECUTE create_leave_policy_leave_type_index_stmt;
DEALLOCATE PREPARE create_leave_policy_leave_type_index_stmt;

SET @leave_requests_has_is_lop = (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'leave_requests'
      AND COLUMN_NAME = 'is_lop'
);

SET @add_is_lop_sql = IF(
    @leave_requests_has_is_lop > 0,
    'SELECT 1',
    'ALTER TABLE leave_requests ADD COLUMN is_lop BOOLEAN NOT NULL DEFAULT FALSE AFTER days_requested'
);

PREPARE add_is_lop_stmt FROM @add_is_lop_sql;
EXECUTE add_is_lop_stmt;
DEALLOCATE PREPARE add_is_lop_stmt;

SET @leave_balance_has_last_accrual_on = (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'leave_balance'
      AND COLUMN_NAME = 'last_accrual_on'
);

SET @add_last_accrual_on_sql = IF(
    @leave_balance_has_last_accrual_on > 0,
    'SELECT 1',
    'ALTER TABLE leave_balance ADD COLUMN last_accrual_on DATE NULL AFTER remaining'
);

PREPARE add_last_accrual_on_stmt FROM @add_last_accrual_on_sql;
EXECUTE add_last_accrual_on_stmt;
DEALLOCATE PREPARE add_last_accrual_on_stmt;

SET @leave_balance_has_last_carry_forward_year = (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'leave_balance'
      AND COLUMN_NAME = 'last_carry_forward_year'
);

SET @add_last_carry_forward_year_sql = IF(
    @leave_balance_has_last_carry_forward_year > 0,
    'SELECT 1',
    'ALTER TABLE leave_balance ADD COLUMN last_carry_forward_year INT NULL AFTER last_accrual_on'
);

PREPARE add_last_carry_forward_year_stmt FROM @add_last_carry_forward_year_sql;
EXECUTE add_last_carry_forward_year_stmt;
DEALLOCATE PREPARE add_last_carry_forward_year_stmt;

SET @leave_balance_remaining_check_exists = (
    SELECT COUNT(*)
    FROM information_schema.TABLE_CONSTRAINTS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'leave_balance'
      AND CONSTRAINT_NAME = 'chk_leave_balance_remaining'
      AND CONSTRAINT_TYPE = 'CHECK'
);

SET @drop_leave_balance_remaining_check_sql = IF(
    @leave_balance_remaining_check_exists > 0,
    'ALTER TABLE leave_balance DROP CHECK chk_leave_balance_remaining',
    'SELECT 1'
);

PREPARE drop_leave_balance_remaining_check_stmt FROM @drop_leave_balance_remaining_check_sql;
EXECUTE drop_leave_balance_remaining_check_stmt;
DEALLOCATE PREPARE drop_leave_balance_remaining_check_stmt;
