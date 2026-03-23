ALTER TABLE tenants
    ADD COLUMN tenant_code VARCHAR(32) NULL;

UPDATE tenants
SET tenant_code = UPPER(REPLACE(id, '-', ''))
WHERE tenant_code IS NULL OR tenant_code = '';

ALTER TABLE tenants
    MODIFY COLUMN tenant_code VARCHAR(32) NOT NULL;

ALTER TABLE tenants
    ADD CONSTRAINT uq_tenants_tenant_code UNIQUE (tenant_code);

ALTER TABLE tenants
    ADD CONSTRAINT chk_tenants_tenant_code_format CHECK (tenant_code REGEXP '^[A-Z0-9]+$');

ALTER TABLE users
    MODIFY COLUMN id VARCHAR(64) NOT NULL;

ALTER TABLE users
    ADD COLUMN is_first_login BOOLEAN NOT NULL DEFAULT TRUE;

-- Existing users are treated as already onboarded.
UPDATE users
SET is_first_login = FALSE;

CREATE TABLE tenant_sequences (
    tenant_id CHAR(36) NOT NULL PRIMARY KEY,
    last_sequence BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_tenant_sequences_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id) ON DELETE CASCADE
);

INSERT INTO tenant_sequences (tenant_id, last_sequence)
SELECT t.id,
       COALESCE(MAX(CAST(SUBSTRING_INDEX(u.id, '-', -1) AS UNSIGNED)), 0)
FROM tenants t
         LEFT JOIN users u ON u.tenant_id = t.id AND u.id REGEXP '^[A-Z0-9]+-[0-9]+$'
GROUP BY t.id;
