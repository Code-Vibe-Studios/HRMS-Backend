ALTER TABLE tenants
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN deactivated_at TIMESTAMP NULL,
    ADD COLUMN deleted_at TIMESTAMP NULL;

ALTER TABLE tenants
    ADD CONSTRAINT chk_tenants_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'DELETED'));

CREATE INDEX idx_tenants_status ON tenants (status);
CREATE INDEX idx_tenants_tenant_code ON tenants (tenant_code);
