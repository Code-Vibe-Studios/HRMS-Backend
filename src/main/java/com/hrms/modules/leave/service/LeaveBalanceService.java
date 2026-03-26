package com.hrms.modules.leave.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.modules.leave.dto.LeaveBalanceOverrideRequest;
import com.hrms.modules.leave.dto.LeaveBalanceResponse;
import com.hrms.modules.leave.entity.LeaveBalanceEntity;
import com.hrms.modules.leave.entity.LeavePolicyEntity;
import com.hrms.modules.leave.entity.LeaveTypeEntity;
import com.hrms.modules.leave.repository.LeaveBalanceRepository;
import com.hrms.modules.leave.repository.LeavePolicyRepository;
import com.hrms.modules.leave.repository.LeaveTypeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.hrms.modules.leave.util.LeaveDecimalUtils.decimal;
import static com.hrms.modules.leave.util.LeaveDecimalUtils.scale;
import static com.hrms.modules.leave.util.LeaveDecimalUtils.ZERO;

@Service
@RequiredArgsConstructor
public class LeaveBalanceService {

    private final LeaveBalanceRepository leaveBalanceRepository;
    private final LeaveTypeRepository leaveTypeRepository;
    private final LeavePolicyRepository leavePolicyRepository;
    private final TenantUserLookupService tenantUserLookupService;
    private final LeavePolicyService leavePolicyService;
    private final LeaveLedgerWriteService leaveLedgerWriteService;

    public List<LeaveBalanceResponse> getMyBalance() {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        ensureTenantUser(actor);
        if (actor.role() == Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ADMIN cannot access personal leave balance");
        }

        List<LeaveTypeEntity> activeLeaveTypes = leaveTypeRepository.findAllByIsActiveTrueOrderByNameAsc();
        Map<UUID, LeaveBalanceEntity> balancesByType = leaveBalanceRepository.findAllByUserIdOrderByCreatedAtDesc(actor.userId())
                .stream()
                .collect(Collectors.toMap(LeaveBalanceEntity::getLeaveTypeId, balance -> balance, (left, right) -> left));
        Map<UUID, LeavePolicyEntity> policiesByType = leavePolicyRepository.findAllByTenantIdOrderByCreatedAtDesc(actor.tenantId())
                .stream()
                .collect(Collectors.toMap(LeavePolicyEntity::getLeaveTypeId, policy -> policy, (left, right) -> left));
        var currentUser = tenantUserLookupService.getTenantUser(actor.userId(), actor.tenantId());

        return activeLeaveTypes.stream()
                .map(leaveType -> {
                    LeavePolicyEntity policy = policiesByType.get(leaveType.getId());
                    if (policy != null && leavePolicyService.isInProbation(currentUser, policy, LocalDate.now())) {
                        return zeroResponse(leaveType);
                    }

                    LeaveBalanceEntity balance = balancesByType.get(leaveType.getId());
                    if (balance == null) {
                        return zeroResponse(leaveType);
                    }
                    return toResponse(balance, leaveType.getName());
                })
                .toList();
    }

    @Transactional(transactionManager = "tenantTransactionManager")
    public LeaveBalanceResponse overrideBalance(String userId, LeaveBalanceOverrideRequest request) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        ensureTenantUser(actor);
        ensureRole(actor, Role.HR);
        tenantUserLookupService.getTenantUser(userId, actor.tenantId());

        if (scale(request.used()).compareTo(scale(request.total())) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "used cannot be greater than total");
        }

        LeaveTypeEntity leaveType = leaveTypeRepository.findById(request.leaveTypeId())
                .orElseThrow(() -> new ResourceNotFoundException("Leave type not found"));

        LeaveBalanceEntity balance = leaveBalanceRepository.findByUserIdAndLeaveTypeIdForUpdate(userId, request.leaveTypeId())
                .orElseGet(() -> LeaveBalanceEntity.builder()
                        .id(UUID.randomUUID())
                        .userId(userId)
                        .leaveTypeId(request.leaveTypeId())
                        .total(ZERO)
                        .used(ZERO)
                        .remaining(ZERO)
                        .build());

        BigDecimal remaining = scale(request.total()).subtract(scale(request.used()));
        BigDecimal currentRemaining = scale(balance.getRemaining());
        balance.setTotal(request.total());
        balance.setUsed(request.used());
        balance.setRemaining(remaining);

        LeaveBalanceEntity saved = leaveLedgerWriteService.applyPolicyAdjustment(
                balance,
                actor.tenantId(),
                remaining.subtract(currentRemaining),
                "BALANCE_OVERRIDE"
        );
        return toResponse(saved, leaveType.getName());
    }

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public UUID resolveLeaveTypeId(UUID requestedLeaveTypeId) {
        if (requestedLeaveTypeId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "leaveTypeId is required");
        }
        leaveTypeRepository.findByIdAndIsActiveTrue(requestedLeaveTypeId)
                .orElseThrow(() -> new ResourceNotFoundException("Leave type not found or inactive"));
        return requestedLeaveTypeId;
    }

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public void ensureSufficientBalance(String userId, UUID leaveTypeId, int daysRequested) {
        LeaveBalanceEntity balance = leaveBalanceRepository.findByUserIdAndLeaveTypeId(userId, leaveTypeId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Leave balance not initialized for user"));

        if (scale(balance.getRemaining()).compareTo(decimal(daysRequested)) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Insufficient leave balance");
        }
    }

    @Transactional(transactionManager = "tenantTransactionManager", propagation = Propagation.MANDATORY)
    public void deductBalanceInCurrentTransaction(String userId, UUID leaveTypeId, int daysRequested) {
        if (leaveTypeId == null) {
            return;
        }

        LeaveBalanceEntity balance = leaveBalanceRepository.findByUserIdAndLeaveTypeIdForUpdate(userId, leaveTypeId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Leave balance not initialized for user"));

        BigDecimal requestedDays = decimal(daysRequested);
        if (scale(balance.getRemaining()).compareTo(requestedDays) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Insufficient leave balance");
        }

        balance.setUsed(scale(balance.getUsed()).add(requestedDays));
        balance.setRemaining(scale(balance.getRemaining()).subtract(requestedDays));
        leaveBalanceRepository.save(balance);
    }

    private LeaveBalanceResponse toResponse(LeaveBalanceEntity balance, String leaveTypeName) {
        return LeaveBalanceResponse.builder()
                .leaveTypeId(balance.getLeaveTypeId())
                .leaveTypeName(leaveTypeName)
                .total(balance.getTotal())
                .used(balance.getUsed())
                .remaining(balance.getRemaining())
                .build();
    }

    private LeaveBalanceResponse zeroResponse(LeaveTypeEntity leaveType) {
        return LeaveBalanceResponse.builder()
                .leaveTypeId(leaveType.getId())
                .leaveTypeName(leaveType.getName())
                .total(ZERO)
                .used(ZERO)
                .remaining(ZERO)
                .build();
    }

    private void ensureTenantUser(AuthenticatedUser actor) {
        if (actor.tenantId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Operation is only allowed for tenant users");
        }
    }

    private void ensureRole(AuthenticatedUser actor, Role expectedRole) {
        if (actor.role() != expectedRole) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Insufficient permission");
        }
    }
}
