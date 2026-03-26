CREATE TABLE IF NOT EXISTS import_batches (
    id CHAR(36) NOT NULL PRIMARY KEY,
    tenant_id CHAR(36) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    file_checksum VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    total_rows INT NOT NULL DEFAULT 0,
    unique_user_count INT NOT NULL DEFAULT 0,
    created_user_count INT NOT NULL DEFAULT 0,
    reused_user_count INT NOT NULL DEFAULT 0,
    attendance_record_count INT NOT NULL DEFAULT 0,
    leave_ledger_record_count INT NOT NULL DEFAULT 0,
    error_count INT NOT NULL DEFAULT 0,
    failure_message VARCHAR(500) NULL,
    uploaded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMP NULL,
    CONSTRAINT uq_import_batches_tenant_checksum UNIQUE (tenant_id, file_checksum)
);

SET @import_batches_uploaded_index_exists = (
    SELECT COUNT(*)
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'import_batches'
      AND INDEX_NAME = 'idx_import_batches_tenant_uploaded_at'
);

SET @add_import_batches_uploaded_index_sql = IF(
    @import_batches_uploaded_index_exists = 0,
    'CREATE INDEX idx_import_batches_tenant_uploaded_at ON import_batches (tenant_id, uploaded_at)',
    'SELECT 1'
);

PREPARE add_import_batches_uploaded_index_stmt FROM @add_import_batches_uploaded_index_sql;
EXECUTE add_import_batches_uploaded_index_stmt;
DEALLOCATE PREPARE add_import_batches_uploaded_index_stmt;

CREATE TABLE IF NOT EXISTS import_batch_errors (
    id CHAR(36) NOT NULL PRIMARY KEY,
    batch_id CHAR(36) NOT NULL,
    stage VARCHAR(32) NOT NULL,
    error_row_number INT NULL,
    message VARCHAR(500) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_import_batch_errors_batch FOREIGN KEY (batch_id) REFERENCES import_batches (id) ON DELETE CASCADE
);

SET @import_batch_errors_stage_index_exists = (
    SELECT COUNT(*)
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'import_batch_errors'
      AND INDEX_NAME = 'idx_import_batch_errors_batch_stage'
);

SET @add_import_batch_errors_stage_index_sql = IF(
    @import_batch_errors_stage_index_exists = 0,
    'CREATE INDEX idx_import_batch_errors_batch_stage ON import_batch_errors (batch_id, stage)',
    'SELECT 1'
);

PREPARE add_import_batch_errors_stage_index_stmt FROM @add_import_batch_errors_stage_index_sql;
EXECUTE add_import_batch_errors_stage_index_stmt;
DEALLOCATE PREPARE add_import_batch_errors_stage_index_stmt;

CREATE TABLE IF NOT EXISTS attendance_summary (
    id CHAR(36) NOT NULL PRIMARY KEY,
    user_id VARCHAR(64) NOT NULL,
    month DATE NOT NULL,
    present_count INT NOT NULL,
    absent_count INT NOT NULL,
    half_day_count INT NOT NULL,
    total_count INT NOT NULL,
    batch_id CHAR(36) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uq_attendance_summary_user_month UNIQUE (user_id, month),
    CONSTRAINT fk_attendance_summary_batch FOREIGN KEY (batch_id) REFERENCES import_batches (id) ON DELETE CASCADE,
    CONSTRAINT chk_attendance_summary_present CHECK (present_count >= 0),
    CONSTRAINT chk_attendance_summary_absent CHECK (absent_count >= 0),
    CONSTRAINT chk_attendance_summary_half_day CHECK (half_day_count >= 0),
    CONSTRAINT chk_attendance_summary_total CHECK (total_count >= 0)
);

SET @attendance_summary_month_batch_index_exists = (
    SELECT COUNT(*)
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'attendance_summary'
      AND INDEX_NAME = 'idx_attendance_summary_user_month_batch'
);

SET @add_attendance_summary_month_batch_index_sql = IF(
    @attendance_summary_month_batch_index_exists = 0,
    'CREATE INDEX idx_attendance_summary_user_month_batch ON attendance_summary (user_id, month, batch_id)',
    'SELECT 1'
);

PREPARE add_attendance_summary_month_batch_index_stmt FROM @add_attendance_summary_month_batch_index_sql;
EXECUTE add_attendance_summary_month_batch_index_stmt;
DEALLOCATE PREPARE add_attendance_summary_month_batch_index_stmt;

ALTER TABLE leave_balance
    MODIFY COLUMN total DECIMAL(10,2) NOT NULL;

ALTER TABLE leave_balance
    MODIFY COLUMN used DECIMAL(10,2) NOT NULL DEFAULT 0.00;

ALTER TABLE leave_balance
    MODIFY COLUMN remaining DECIMAL(10,2) NOT NULL;

SET @drop_leave_balance_remaining_check_sql = (
    SELECT IF(
        COUNT(*) > 0,
        'ALTER TABLE leave_balance DROP CHECK chk_leave_balance_remaining',
        'SELECT 1'
    )
    FROM information_schema.TABLE_CONSTRAINTS
    WHERE CONSTRAINT_SCHEMA = DATABASE()
      AND TABLE_NAME = 'leave_balance'
      AND CONSTRAINT_NAME = 'chk_leave_balance_remaining'
);

PREPARE drop_leave_balance_remaining_check_stmt FROM @drop_leave_balance_remaining_check_sql;
EXECUTE drop_leave_balance_remaining_check_stmt;
DEALLOCATE PREPARE drop_leave_balance_remaining_check_stmt;

ALTER TABLE leave_ledger
    MODIFY COLUMN change_amount DECIMAL(10,2) NOT NULL;

SET @leave_ledger_batch_col_exists = (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'leave_ledger'
      AND COLUMN_NAME = 'batch_id'
);

SET @add_leave_ledger_batch_sql = IF(
    @leave_ledger_batch_col_exists = 0,
    'ALTER TABLE leave_ledger ADD COLUMN batch_id CHAR(36) NULL AFTER reason',
    'SELECT 1'
);

PREPARE add_leave_ledger_batch_stmt FROM @add_leave_ledger_batch_sql;
EXECUTE add_leave_ledger_batch_stmt;
DEALLOCATE PREPARE add_leave_ledger_batch_stmt;

SET @leave_ledger_import_month_col_exists = (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'leave_ledger'
      AND COLUMN_NAME = 'import_month'
);

SET @add_leave_ledger_import_month_sql = IF(
    @leave_ledger_import_month_col_exists = 0,
    'ALTER TABLE leave_ledger ADD COLUMN import_month DATE NULL AFTER reference_id',
    'SELECT 1'
);

PREPARE add_leave_ledger_import_month_stmt FROM @add_leave_ledger_import_month_sql;
EXECUTE add_leave_ledger_import_month_stmt;
DEALLOCATE PREPARE add_leave_ledger_import_month_stmt;

SET @drop_leave_ledger_reason_check_sql = (
    SELECT IF(
        COUNT(*) > 0,
        'ALTER TABLE leave_ledger DROP CHECK chk_leave_ledger_reason',
        'SELECT 1'
    )
    FROM information_schema.TABLE_CONSTRAINTS
    WHERE CONSTRAINT_SCHEMA = DATABASE()
      AND TABLE_NAME = 'leave_ledger'
      AND CONSTRAINT_NAME = 'chk_leave_ledger_reason'
);

PREPARE drop_leave_ledger_reason_check_stmt FROM @drop_leave_ledger_reason_check_sql;
EXECUTE drop_leave_ledger_reason_check_stmt;
DEALLOCATE PREPARE drop_leave_ledger_reason_check_stmt;

ALTER TABLE leave_ledger
    ADD CONSTRAINT chk_leave_ledger_reason
        CHECK (reason IN ('ACCRUAL', 'APPLIED', 'CANCELLED', 'POLICY_ADJUSTMENT', 'IMPORT'));

SET @leave_ledger_batch_index_exists = (
    SELECT COUNT(*)
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'leave_ledger'
      AND INDEX_NAME = 'idx_leave_ledger_batch_id'
);

SET @add_leave_ledger_batch_index_sql = IF(
    @leave_ledger_batch_index_exists = 0,
    'CREATE INDEX idx_leave_ledger_batch_id ON leave_ledger (batch_id)',
    'SELECT 1'
);

PREPARE add_leave_ledger_batch_index_stmt FROM @add_leave_ledger_batch_index_sql;
EXECUTE add_leave_ledger_batch_index_stmt;
DEALLOCATE PREPARE add_leave_ledger_batch_index_stmt;

SET @leave_ledger_import_index_exists = (
    SELECT COUNT(*)
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'leave_ledger'
      AND INDEX_NAME = 'idx_leave_ledger_tenant_user_import_month'
);

SET @add_leave_ledger_import_index_sql = IF(
    @leave_ledger_import_index_exists = 0,
    'CREATE INDEX idx_leave_ledger_tenant_user_import_month ON leave_ledger (tenant_id, user_id, import_month)',
    'SELECT 1'
);

PREPARE add_leave_ledger_import_index_stmt FROM @add_leave_ledger_import_index_sql;
EXECUTE add_leave_ledger_import_index_stmt;
DEALLOCATE PREPARE add_leave_ledger_import_index_stmt;

SET @leave_ledger_import_unique_exists = (
    SELECT COUNT(*)
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'leave_ledger'
      AND INDEX_NAME = 'uq_leave_ledger_import_reason'
);

SET @add_leave_ledger_import_unique_sql = IF(
    @leave_ledger_import_unique_exists = 0,
    'ALTER TABLE leave_ledger ADD CONSTRAINT uq_leave_ledger_import_reason UNIQUE (user_id, leave_type_id, import_month, reason)',
    'SELECT 1'
);

PREPARE add_leave_ledger_import_unique_stmt FROM @add_leave_ledger_import_unique_sql;
EXECUTE add_leave_ledger_import_unique_stmt;
DEALLOCATE PREPARE add_leave_ledger_import_unique_stmt;
