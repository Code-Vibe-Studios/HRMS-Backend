SET @tenant_id_col_exists = (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'leave_types'
      AND COLUMN_NAME = 'tenant_id'
);

SET @drop_tenant_id_sql = IF(
    @tenant_id_col_exists > 0,
    'ALTER TABLE leave_types DROP COLUMN tenant_id',
    'SELECT 1'
);

PREPARE drop_tenant_id_stmt FROM @drop_tenant_id_sql;
EXECUTE drop_tenant_id_stmt;
DEALLOCATE PREPARE drop_tenant_id_stmt;
