package com.hrms.modules.leave.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.UserRepository;
import com.hrms.modules.leave.dto.LeaveBalanceActionResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LeaveBalanceAdminService {

    private final UserRepository userRepository;
    private final LeaveBalanceProvisioningService leaveBalanceProvisioningService;

    public LeaveBalanceActionResponse recalculateLeaveBalances() {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        UUID tenantId = requireTenantAdmin(actor);

        List<UserEntity> users = userRepository.findAllByTenantId(tenantId);
        leaveBalanceProvisioningService.recalculateBalancesForUsers(users);

        return new LeaveBalanceActionResponse("Leave balances recalculated successfully");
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
}
