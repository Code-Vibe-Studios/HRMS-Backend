package com.hrms.modules.leave.service;

import com.hrms.master.entity.TenantEntity;
import com.hrms.master.repository.TenantRepository;
import com.hrms.modules.user.event.UserCreatedEvent;
import com.hrms.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class UserCreatedLeaveBalanceListener {

    private final TenantRepository tenantRepository;
    private final LeaveBalanceProvisioningService leaveBalanceProvisioningService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onUserCreated(UserCreatedEvent event) {
        TenantEntity tenant = tenantRepository.findById(event.tenantId()).orElse(null);
        if (tenant == null) {
            log.warn("Skipping leave balance provisioning. Tenant not found: {}", event.tenantId());
            return;
        }

        String previousTenant = TenantContext.getCurrentTenant();
        try {
            TenantContext.setCurrentTenant(tenant.getDatabaseName());
            leaveBalanceProvisioningService.provisionBalancesForUser(event.tenantId(), event.userId(), event.joiningDate());
        } catch (Exception exception) {
            log.error("Failed to provision leave balances for new user {}", event.userId(), exception);
        } finally {
            if (previousTenant != null && !previousTenant.isBlank()) {
                TenantContext.setCurrentTenant(previousTenant);
            } else {
                TenantContext.clear();
            }
        }
    }
}
