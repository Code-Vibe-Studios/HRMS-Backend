package com.hrms.modules.leave.service;

import com.hrms.common.enums.AccrualType;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.UserRepository;
import com.hrms.modules.leave.entity.LeaveBalanceEntity;
import com.hrms.modules.leave.entity.LeavePolicyEntity;
import com.hrms.modules.leave.entity.LeaveTypeEntity;
import com.hrms.modules.leave.repository.LeaveBalanceRepository;
import com.hrms.modules.leave.repository.LeavePolicyRepository;
import com.hrms.modules.leave.repository.LeaveTypeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.hrms.modules.leave.util.LeaveDecimalUtils.ZERO;
import static com.hrms.modules.leave.util.LeaveDecimalUtils.decimal;
import static com.hrms.modules.leave.util.LeaveDecimalUtils.maxZero;
import static com.hrms.modules.leave.util.LeaveDecimalUtils.scale;

@Slf4j
@Service
@RequiredArgsConstructor
public class LeaveBalanceProvisioningService {

    private final LeaveTypeRepository leaveTypeRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final LeavePolicyRepository leavePolicyRepository;
    private final UserRepository userRepository;
    private final LeaveLedgerWriteService leaveLedgerWriteService;

    @Transactional(transactionManager = "tenantTransactionManager")
    public void provisionBalancesForUser(UUID tenantId, String userId, LocalDate joiningDate) {
        List<LeaveTypeEntity> leaveTypes = leaveTypeRepository.findAllByOrderByNameAsc();
        if (leaveTypes.isEmpty()) {
            return;
        }

        LocalDate asOfDate = LocalDate.now();
        LocalDate effectiveJoiningDate = joiningDate != null ? joiningDate : asOfDate;
        Map<UUID, LeavePolicyEntity> policiesByType = loadPoliciesByType(tenantId);
        Set<UUID> existingLeaveTypeIds = new HashSet<>(leaveBalanceRepository.findLeaveTypeIdsByUserId(userId));

        leaveTypes.stream()
                .filter(leaveType -> !existingLeaveTypeIds.contains(leaveType.getId()))
                .map(leaveType -> buildBalanceRecord(
                        userId,
                        effectiveJoiningDate,
                        leaveType,
                        policiesByType.get(leaveType.getId()),
                        asOfDate
                ))
                .forEach(balance -> saveBalanceWithOpeningLedger(balance, tenantId, "BALANCE_INIT"));
    }

    @Transactional(transactionManager = "tenantTransactionManager")
    public void provisionBalancesForExistingUsers(UUID tenantId, LeaveTypeEntity leaveType) {
        List<UserEntity> users = userRepository.findAllByTenantId(tenantId);
        LeavePolicyEntity policy = loadPoliciesByType(tenantId).get(leaveType.getId());
        LocalDate asOfDate = LocalDate.now();

        for (UserEntity user : users) {
            LocalDate joiningDate = user.getJoiningDate() != null ? user.getJoiningDate() : asOfDate;
            createBalanceIfMissing(tenantId, user.getId(), joiningDate, leaveType, policy, asOfDate);
        }
    }

    @Transactional(transactionManager = "tenantTransactionManager")
    public LeaveBalanceRepairResult fixLeaveBalancesForUsers(List<UserEntity> users) {
        if (users == null || users.isEmpty()) {
            return LeaveBalanceRepairResult.empty();
        }

        List<LeaveTypeEntity> leaveTypes = leaveTypeRepository.findAllByOrderByNameAsc();
        if (leaveTypes.isEmpty()) {
            return LeaveBalanceRepairResult.empty();
        }

        UUID tenantId = resolveTenantId(users);
        Map<UUID, LeavePolicyEntity> policiesByType = loadPoliciesByType(tenantId);
        LocalDate asOfDate = LocalDate.now();
        List<String> userIds = users.stream().map(UserEntity::getId).toList();

        Map<String, Map<UUID, LeaveBalanceEntity>> balancesByUserAndType = leaveBalanceRepository.findAllByUserIdIn(userIds)
                .stream()
                .collect(Collectors.groupingBy(
                        LeaveBalanceEntity::getUserId,
                        Collectors.toMap(LeaveBalanceEntity::getLeaveTypeId, Function.identity(), (left, right) -> left, LinkedHashMap::new)
                ));

        int createdCount = 0;
        int updatedCount = 0;

        for (UserEntity user : users) {
            LocalDate joiningDate = user.getJoiningDate() != null ? user.getJoiningDate() : asOfDate;
            Map<UUID, LeaveBalanceEntity> existingBalances = balancesByUserAndType.getOrDefault(user.getId(), Map.of());

            for (LeaveTypeEntity leaveType : leaveTypes) {
                LeavePolicyEntity policy = policiesByType.get(leaveType.getId());
                LeaveBalanceEntity existingBalance = existingBalances.get(leaveType.getId());
                if (existingBalance == null) {
                    saveBalanceWithOpeningLedger(
                            buildBalanceRecord(user.getId(), joiningDate, leaveType, policy, asOfDate),
                            tenantId,
                            "LEAVE_BALANCE_REPAIR"
                    );
                    createdCount++;
                    continue;
                }

                if (existingBalance.getTotal() != null && scale(existingBalance.getTotal()).compareTo(ZERO) == 0) {
                    BigDecimal previousRemaining = scale(existingBalance.getRemaining());
                    updateZeroTotalBalance(existingBalance, joiningDate, leaveType, policy, asOfDate);
                    leaveLedgerWriteService.applyPolicyAdjustment(
                            existingBalance,
                            tenantId,
                            scale(existingBalance.getRemaining()).subtract(previousRemaining),
                            "LEAVE_BALANCE_REPAIR"
                    );
                    updatedCount++;
                }
            }
        }

        return new LeaveBalanceRepairResult(createdCount, updatedCount);
    }

    @Transactional(transactionManager = "tenantTransactionManager")
    public void recalculateBalancesForUsers(List<UserEntity> users) {
        if (users == null || users.isEmpty()) {
            return;
        }

        UUID tenantId = resolveTenantId(users);
        Map<UUID, LeavePolicyEntity> policiesByType = loadPoliciesByType(tenantId);
        List<LeaveTypeEntity> leaveTypes = leaveTypeRepository.findAllByOrderByNameAsc();
        LocalDate asOfDate = LocalDate.now();
        List<String> userIds = users.stream().map(UserEntity::getId).toList();
        Map<String, Map<UUID, LeaveBalanceEntity>> balancesByUserAndType = leaveBalanceRepository.findAllByUserIdIn(userIds)
                .stream()
                .collect(Collectors.groupingBy(
                        LeaveBalanceEntity::getUserId,
                        Collectors.toMap(LeaveBalanceEntity::getLeaveTypeId, Function.identity(), (left, right) -> left, LinkedHashMap::new)
                ));

        for (UserEntity user : users) {
            LocalDate joiningDate = user.getJoiningDate() != null ? user.getJoiningDate() : asOfDate;
            Map<UUID, LeaveBalanceEntity> existingBalances = balancesByUserAndType.getOrDefault(user.getId(), Map.of());
            for (LeaveTypeEntity leaveType : leaveTypes) {
                LeavePolicyEntity policy = policiesByType.get(leaveType.getId());
                LeaveBalanceEntity existingBalance = existingBalances.get(leaveType.getId());
                int recalculatedTotal = calculateInitialTotal(leaveType, policy, joiningDate, asOfDate);

                if (existingBalance == null) {
                    saveBalanceWithOpeningLedger(
                            buildBalanceRecord(user.getId(), joiningDate, leaveType, policy, asOfDate),
                            tenantId,
                            "LEAVE_BALANCE_RECALC"
                    );
                    continue;
                }

                BigDecimal total = decimal(recalculatedTotal);
                BigDecimal used = scale(existingBalance.getUsed());
                BigDecimal previousRemaining = scale(existingBalance.getRemaining());
                existingBalance.setTotal(total);
                existingBalance.setRemaining(maxZero(total.subtract(used)));
                existingBalance.setLastAccrualOn(resolveLastAccrualOn(policy, joiningDate, asOfDate));
                existingBalance.setLastCarryForwardYear(asOfDate.getYear());

                leaveLedgerWriteService.applyPolicyAdjustment(
                        existingBalance,
                        tenantId,
                        scale(existingBalance.getRemaining()).subtract(previousRemaining),
                        "LEAVE_BALANCE_RECALC"
                );
            }
        }
    }

    private void createBalanceIfMissing(
            UUID tenantId,
            String userId,
            LocalDate joiningDate,
            LeaveTypeEntity leaveType,
            LeavePolicyEntity policy,
            LocalDate asOfDate
    ) {
        if (leaveBalanceRepository.existsByUserIdAndLeaveTypeId(userId, leaveType.getId())) {
            return;
        }

        createBalanceRecord(tenantId, userId, joiningDate, leaveType, policy, asOfDate);
    }

    private void createBalanceRecord(
            UUID tenantId,
            String userId,
            LocalDate joiningDate,
            LeaveTypeEntity leaveType,
            LeavePolicyEntity policy,
            LocalDate asOfDate
    ) {
        saveBalanceWithOpeningLedger(
                buildBalanceRecord(userId, joiningDate, leaveType, policy, asOfDate),
                tenantId,
                "BALANCE_INIT"
        );
    }

    private void saveBalances(List<LeaveBalanceEntity> balances) {
        try {
            leaveBalanceRepository.saveAll(balances);
        } catch (DataIntegrityViolationException ignored) {
            balances.forEach(this::saveBalanceIfMissing);
        }
    }

    private void saveBalanceIfMissing(LeaveBalanceEntity balance) {
        try {
            leaveBalanceRepository.save(balance);
        } catch (DataIntegrityViolationException ignored) {
            // Concurrent provisioning requests may race. Unique key keeps data consistent.
        }
    }

    private void saveBalanceWithOpeningLedger(LeaveBalanceEntity balance, UUID tenantId, String referenceId) {
        try {
            leaveBalanceRepository.save(balance);
            leaveLedgerWriteService.recordOpeningBalance(balance, tenantId, referenceId);
        } catch (DataIntegrityViolationException ignored) {
            // Concurrent provisioning requests may race. Unique key keeps data consistent.
        }
    }

    private void updateZeroTotalBalance(
            LeaveBalanceEntity balance,
            LocalDate joiningDate,
            LeaveTypeEntity leaveType,
            LeavePolicyEntity policy,
            LocalDate asOfDate
    ) {
        BigDecimal total = decimal(calculateInitialTotal(leaveType, policy, joiningDate, asOfDate));
        BigDecimal used = scale(balance.getUsed());
        BigDecimal remaining = total.subtract(used);

        if (remaining.compareTo(ZERO) < 0) {
            log.warn(
                    "Leave balance repair detected used leaves greater than allocated total for user {} and leave type {}",
                    balance.getUserId(),
                    balance.getLeaveTypeId()
            );
        }

        balance.setTotal(total);
        balance.setUsed(used);
        balance.setRemaining(remaining);
        balance.setLastAccrualOn(resolveLastAccrualOn(policy, joiningDate, asOfDate));
        balance.setLastCarryForwardYear(asOfDate.getYear());
    }

    private LeaveBalanceEntity buildBalanceRecord(
            String userId,
            LocalDate joiningDate,
            LeaveTypeEntity leaveType,
            LeavePolicyEntity policy,
            LocalDate asOfDate
    ) {
        BigDecimal total = decimal(calculateInitialTotal(leaveType, policy, joiningDate, asOfDate));
        return LeaveBalanceEntity.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .leaveTypeId(leaveType.getId())
                .total(total)
                .used(ZERO)
                .remaining(total)
                .lastAccrualOn(resolveLastAccrualOn(policy, joiningDate, asOfDate))
                .lastCarryForwardYear(asOfDate.getYear())
                .build();
    }

    private int calculateInitialTotal(
            LeaveTypeEntity leaveType,
            LeavePolicyEntity policy,
            LocalDate joiningDate,
            LocalDate asOfDate
    ) {
        if (policy == null) {
            return calculateProratedLeaves(leaveType.getAnnualLimit(), joiningDate);
        }

        if (policy.getAccrualRate() == null || policy.getAccrualRate() <= 0 || joiningDate.isAfter(asOfDate)) {
            return 0;
        }

        if (policy.getAccrualType() == AccrualType.YEARLY) {
            return policy.getAccrualRate();
        }

        return countMonthlyAccruals(joiningDate, asOfDate) * policy.getAccrualRate();
    }

    private int countMonthlyAccruals(LocalDate joiningDate, LocalDate asOfDate) {
        LocalDate cursor = LocalDate.of(asOfDate.getYear(), 1, 1);
        int accruals = 0;

        while (!cursor.isAfter(asOfDate)) {
            if (!cursor.isBefore(joiningDate)) {
                accruals++;
            }
            cursor = cursor.plusMonths(1);
        }

        return accruals;
    }

    private LocalDate resolveLastAccrualOn(LeavePolicyEntity policy, LocalDate joiningDate, LocalDate asOfDate) {
        if (policy == null || policy.getAccrualRate() == null || policy.getAccrualRate() <= 0 || joiningDate.isAfter(asOfDate)) {
            return null;
        }

        if (policy.getAccrualType() == AccrualType.YEARLY) {
            LocalDate startOfYear = LocalDate.of(asOfDate.getYear(), 1, 1);
            if (joiningDate.getYear() == asOfDate.getYear() && joiningDate.isAfter(startOfYear)) {
                return joiningDate;
            }
            return startOfYear;
        }

        LocalDate cursor = LocalDate.of(asOfDate.getYear(), 1, 1);
        LocalDate lastAccrual = null;
        while (!cursor.isAfter(asOfDate)) {
            if (!cursor.isBefore(joiningDate)) {
                lastAccrual = cursor;
            }
            cursor = cursor.plusMonths(1);
        }
        return lastAccrual;
    }

    private Map<UUID, LeavePolicyEntity> loadPoliciesByType(UUID tenantId) {
        if (tenantId == null) {
            return Map.of();
        }

        return leavePolicyRepository.findAllByTenantIdOrderByCreatedAtDesc(tenantId)
                .stream()
                .collect(Collectors.toMap(LeavePolicyEntity::getLeaveTypeId, policy -> policy, (left, right) -> left));
    }

    private UUID resolveTenantId(List<UserEntity> users) {
        return users.stream()
                .map(UserEntity::getTenantId)
                .filter(tenantId -> tenantId != null)
                .findFirst()
                .orElse(null);
    }

    public int calculateProratedLeaves(int annualLimit, LocalDate joiningDate) {
        if (annualLimit <= 0) {
            return 0;
        }

        int remainingMonths = Math.max(0, 12 - joiningDate.getMonthValue() + 1);
        return (int) (((long) annualLimit * remainingMonths) / 12);
    }
}
