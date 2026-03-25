package com.hrms.modules.leave.service;

import com.hrms.common.enums.LeaveLedgerReason;
import com.hrms.modules.leave.entity.LeaveBalanceEntity;
import com.hrms.modules.leave.entity.LeaveLedgerEntity;
import com.hrms.modules.leave.repository.LeaveBalanceRepository;
import com.hrms.modules.leave.repository.LeaveLedgerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LeaveLedgerWriteService {

    private final LeaveBalanceRepository leaveBalanceRepository;
    private final LeaveLedgerRepository leaveLedgerRepository;

    @Transactional(transactionManager = "tenantTransactionManager", propagation = Propagation.MANDATORY)
    public void recordOpeningBalance(LeaveBalanceEntity balance, UUID tenantId, String referenceId) {
        if (balance.getRemaining() == null || balance.getRemaining() == 0) {
            return;
        }
        saveLedgerEntry(balance, tenantId, balance.getRemaining(), LeaveLedgerReason.POLICY_ADJUSTMENT, referenceId);
    }

    @Transactional(transactionManager = "tenantTransactionManager", propagation = Propagation.MANDATORY)
    public LeaveBalanceEntity applyApprovedLeave(LeaveBalanceEntity balance, UUID tenantId, int daysRequested, String referenceId) {
        balance.setUsed(valueOrZero(balance.getUsed()) + daysRequested);
        balance.setRemaining(valueOrZero(balance.getRemaining()) - daysRequested);
        return saveBalanceAndLedger(balance, tenantId, -daysRequested, LeaveLedgerReason.APPLIED, referenceId);
    }

    @Transactional(transactionManager = "tenantTransactionManager", propagation = Propagation.MANDATORY)
    public LeaveBalanceEntity applyCancelledLeave(LeaveBalanceEntity balance, UUID tenantId, int daysRequested, String referenceId) {
        balance.setUsed(Math.max(0, valueOrZero(balance.getUsed()) - daysRequested));
        balance.setRemaining(valueOrZero(balance.getRemaining()) + daysRequested);
        return saveBalanceAndLedger(balance, tenantId, daysRequested, LeaveLedgerReason.CANCELLED, referenceId);
    }

    @Transactional(transactionManager = "tenantTransactionManager", propagation = Propagation.MANDATORY)
    public LeaveBalanceEntity applyAccrual(
            LeaveBalanceEntity balance,
            UUID tenantId,
            int accrual,
            String referenceId,
            LocalDate lastAccrualOn,
            Integer lastCarryForwardYear
    ) {
        balance.setTotal(valueOrZero(balance.getTotal()) + accrual);
        balance.setRemaining(valueOrZero(balance.getRemaining()) + accrual);
        balance.setLastAccrualOn(lastAccrualOn);
        if (lastCarryForwardYear != null) {
            balance.setLastCarryForwardYear(lastCarryForwardYear);
        }
        return saveBalanceAndLedger(balance, tenantId, accrual, LeaveLedgerReason.ACCRUAL, referenceId);
    }

    @Transactional(transactionManager = "tenantTransactionManager", propagation = Propagation.MANDATORY)
    public LeaveBalanceEntity applyPolicyAdjustment(LeaveBalanceEntity balance, UUID tenantId, int delta, String referenceId) {
        return saveBalanceAndLedger(balance, tenantId, delta, LeaveLedgerReason.POLICY_ADJUSTMENT, referenceId);
    }

    private LeaveBalanceEntity saveBalanceAndLedger(
            LeaveBalanceEntity balance,
            UUID tenantId,
            int changeValue,
            LeaveLedgerReason reason,
            String referenceId
    ) {
        if (balance.getId() == null) {
            balance.setId(UUID.randomUUID());
        }

        LeaveBalanceEntity savedBalance = leaveBalanceRepository.save(balance);
        if (changeValue != 0) {
            saveLedgerEntry(savedBalance, tenantId, changeValue, reason, referenceId);
        }
        return savedBalance;
    }

    private void saveLedgerEntry(
            LeaveBalanceEntity balance,
            UUID tenantId,
            int changeValue,
            LeaveLedgerReason reason,
            String referenceId
    ) {
        leaveLedgerRepository.save(LeaveLedgerEntity.builder()
                .id(UUID.randomUUID())
                .tenantId(tenantId)
                .userId(balance.getUserId())
                .leaveTypeId(balance.getLeaveTypeId())
                .changeValue(changeValue)
                .reason(reason)
                .referenceId(referenceId)
                .build());
    }

    private int valueOrZero(Integer value) {
        return value == null ? 0 : value;
    }
}
