package com.hrms.tenant;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.common.enums.Role;
import com.hrms.common.enums.TenantStatus;
import com.hrms.common.exception.UnauthorizedException;
import com.hrms.master.entity.TenantEntity;
import com.hrms.master.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class TenantStatusGuard {

    private final TenantRepository tenantRepository;

    @Transactional(readOnly = true, transactionManager = "masterTransactionManager")
    public TenantEntity requireActiveTenant(UUID tenantId) {
        TenantEntity tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new UnauthorizedException("Tenant is inactive or deleted"));
        requireActiveTenant(tenant);
        return tenant;
    }

    public void requireActiveTenant(TenantEntity tenant) {
        if (tenant == null || tenant.getStatus() != TenantStatus.ACTIVE) {
            throw new UnauthorizedException("Tenant is inactive or deleted");
        }
    }

    @Transactional(readOnly = true, transactionManager = "masterTransactionManager")
    public TenantEntity requireActiveTenant(AuthenticatedUser user) {
        if (user == null || user.role() == Role.SUPER_ADMIN) {
            return null;
        }
        if (user.tenantId() == null || user.databaseName() == null || user.databaseName().isBlank()) {
            throw new UnauthorizedException("Tenant context is required for this API");
        }

        TenantEntity tenant = requireActiveTenant(user.tenantId());
        if (!tenant.getDatabaseName().equals(user.databaseName())) {
            throw new UnauthorizedException("Tenant context mismatch");
        }
        return tenant;
    }
}
