package com.hrms.modules.leave.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.master.entity.TenantEntity;
import com.hrms.master.repository.TenantRepository;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.UserRepository;
import com.hrms.tenant.TenantContext;
import com.hrms.modules.leave.dto.LeaveBalanceActionResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class LeaveBalanceAdminService {

    private final TenantRepository tenantRepository;
    private final UserRepository userRepository;
    private final LeaveBalanceProvisioningService leaveBalanceProvisioningService;

    public LeaveBalanceActionResponse recalculateLeaveBalances() {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        UUID tenantId = requireTenantAdmin(actor);

        List<UserEntity> users = userRepository.findAllByTenantId(tenantId);
        leaveBalanceProvisioningService.recalculateBalancesForUsers(users);

        return new LeaveBalanceActionResponse("Leave balances recalculated successfully");
    }

    public LeaveBalanceActionResponse fixLeaveBalances() {
        AuthenticatedUser actor = SecurityUtils.currentUser();

        LeaveBalanceRepairResult result = actor.role() == Role.SUPER_ADMIN
                ? fixLeaveBalancesForAllUsers()
                : fixLeaveBalancesForTenant(requireTenantAdmin(actor), actor.databaseName());

        return new LeaveBalanceActionResponse(
                "Leave balances fixed successfully. Created: " + result.createdCount()
                        + ", Updated: " + result.updatedCount()
        );
    }

    @Transactional(readOnly = true, transactionManager = "masterTransactionManager")
    public LeaveBalanceRepairResult fixLeaveBalancesForAllUsers() {
        LeaveBalanceRepairResult totalResult = LeaveBalanceRepairResult.empty();

        for (TenantEntity tenant : tenantRepository.findAll()) {
            totalResult = totalResult.plus(fixLeaveBalancesForTenant(tenant.getId(), tenant.getDatabaseName()));
        }

        return totalResult;
    }

    @Transactional(readOnly = true, transactionManager = "masterTransactionManager")
    public LeaveBalanceRepairResult fixLeaveBalancesForTenant(UUID tenantId, String tenantDatabaseName) {
        List<UserEntity> users = userRepository.findAllByTenantId(tenantId);
        if (users.isEmpty()) {
            return LeaveBalanceRepairResult.empty();
        }

        if (tenantDatabaseName == null || tenantDatabaseName.isBlank()) {
            log.warn("Skipping leave balance repair for tenant {} because tenant database is missing", tenantId);
            return LeaveBalanceRepairResult.empty();
        }

        String previousTenant = TenantContext.getCurrentTenant();
        try {
            TenantContext.setCurrentTenant(tenantDatabaseName);
            return leaveBalanceProvisioningService.fixLeaveBalancesForUsers(users);
        } catch (Exception exception) {
            log.error("Failed to fix leave balances for tenant {}", tenantId, exception);
            return LeaveBalanceRepairResult.empty();
        } finally {
            restoreTenantContext(previousTenant);
        }
    }

    private UUID requireTenantAdmin(AuthenticatedUser actor) {
        if (actor.tenantId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Operation is only allowed for tenant users");
        }
        if (actor.role() != Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only ADMIN can recalculate leave balances");
        }
        return actor.tenantId();
    }

    private void restoreTenantContext(String previousTenant) {
        if (previousTenant != null && !previousTenant.isBlank()) {
            TenantContext.setCurrentTenant(previousTenant);
            return;
        }

        TenantContext.clear();
    }
}
