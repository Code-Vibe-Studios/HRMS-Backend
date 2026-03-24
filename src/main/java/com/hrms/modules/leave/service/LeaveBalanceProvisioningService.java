package com.hrms.modules.leave.service;

import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.UserRepository;
import com.hrms.modules.leave.entity.LeaveBalanceEntity;
import com.hrms.modules.leave.entity.LeaveTypeEntity;
import com.hrms.modules.leave.repository.LeaveBalanceRepository;
import com.hrms.modules.leave.repository.LeaveTypeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LeaveBalanceProvisioningService {

    private final LeaveTypeRepository leaveTypeRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final UserRepository userRepository;

    public void provisionBalancesForUser(String userId, LocalDate joiningDate) {
        List<LeaveTypeEntity> leaveTypes = leaveTypeRepository.findAllByOrderByNameAsc();
        if (leaveTypes.isEmpty()) {
            return;
        }

        LocalDate effectiveJoiningDate = joiningDate != null ? joiningDate : LocalDate.now();
        Set<UUID> existingLeaveTypeIds = new HashSet<>(leaveBalanceRepository.findLeaveTypeIdsByUserId(userId));

        List<LeaveBalanceEntity> missingBalances = leaveTypes.stream()
                .filter(leaveType -> !existingLeaveTypeIds.contains(leaveType.getId()))
                .map(leaveType -> buildBalanceRecord(userId, effectiveJoiningDate, leaveType))
                .toList();

        if (missingBalances.isEmpty()) {
            return;
        }

        saveBalances(missingBalances);
    }

    public void provisionBalancesForExistingUsers(UUID tenantId, LeaveTypeEntity leaveType) {
        List<UserEntity> users = userRepository.findAllByTenantId(tenantId);
        for (UserEntity user : users) {
            LocalDate joiningDate = user.getJoiningDate() != null ? user.getJoiningDate() : LocalDate.now();
            createBalanceIfMissing(user.getId(), joiningDate, leaveType);
        }
    }

    @Transactional(transactionManager = "tenantTransactionManager")
    public void recalculateBalancesForUsers(List<UserEntity> users) {
        leaveBalanceRepository.deleteAllInBatch();

        List<LeaveTypeEntity> leaveTypes = leaveTypeRepository.findAllByOrderByNameAsc();
        for (UserEntity user : users) {
            LocalDate joiningDate = user.getJoiningDate() != null ? user.getJoiningDate() : LocalDate.now();
            for (LeaveTypeEntity leaveType : leaveTypes) {
                createBalanceRecord(user.getId(), joiningDate, leaveType);
            }
        }
    }

    private void createBalanceIfMissing(String userId, LocalDate joiningDate, LeaveTypeEntity leaveType) {
        if (leaveBalanceRepository.existsByUserIdAndLeaveTypeId(userId, leaveType.getId())) {
            return;
        }

        createBalanceRecord(userId, joiningDate, leaveType);
    }

    private void createBalanceRecord(String userId, LocalDate joiningDate, LeaveTypeEntity leaveType) {
        saveBalanceIfMissing(buildBalanceRecord(userId, joiningDate, leaveType));
    }

    private void saveBalances(List<LeaveBalanceEntity> balances) {
        try {
            leaveBalanceRepository.saveAll(balances);
        } catch (DataIntegrityViolationException ignored) {
            // Fall back to row-by-row inserts so an existing balance does not block the rest.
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

    private LeaveBalanceEntity buildBalanceRecord(String userId, LocalDate joiningDate, LeaveTypeEntity leaveType) {
        int total = calculateProratedLeaves(leaveType.getAnnualLimit(), joiningDate);
        return LeaveBalanceEntity.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .leaveTypeId(leaveType.getId())
                .total(total)
                .used(0)
                .remaining(total)
                .build();
    }

    public int calculateProratedLeaves(int annualLimit, LocalDate joiningDate) {
        if (annualLimit <= 0) {
            return 0;
        }

        int remainingMonths = Math.max(0, 12 - joiningDate.getMonthValue() + 1);
        return (annualLimit / 12) * remainingMonths;
    }
}
