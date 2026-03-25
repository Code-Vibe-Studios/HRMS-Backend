CREATE TABLE IF NOT EXISTS leave_ledger (
    id CHAR(36) NOT NULL PRIMARY KEY,
    tenant_id CHAR(36) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    leave_type_id CHAR(36) NOT NULL,
    change_amount INT NOT NULL,
    reason VARCHAR(32) NOT NULL,
    reference_id VARCHAR(64) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_leave_ledger_leave_type FOREIGN KEY (leave_type_id) REFERENCES leave_types (id) ON DELETE CASCADE,
    CONSTRAINT chk_leave_ledger_reason CHECK (reason IN ('ACCRUAL', 'APPLIED', 'CANCELLED', 'POLICY_ADJUSTMENT')),
    CONSTRAINT chk_leave_ledger_change_amount CHECK (change_amount <> 0)
);

CREATE INDEX idx_leave_ledger_tenant_user_created_at ON leave_ledger (tenant_id, user_id, created_at);

INSERT INTO leave_ledger (id, tenant_id, user_id, leave_type_id, change_amount, reason, reference_id, created_at)
SELECT UUID(),
       t.id,
       lb.user_id,
       lb.leave_type_id,
       lb.remaining,
       'POLICY_ADJUSTMENT',
       'BALANCE_BACKFILL',
       CURRENT_TIMESTAMP
FROM leave_balance lb
JOIN `${master_catalog}`.tenants t ON t.database_name = DATABASE()
WHERE lb.remaining <> 0;
