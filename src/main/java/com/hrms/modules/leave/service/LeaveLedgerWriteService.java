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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static com.hrms.modules.leave.util.LeaveDecimalUtils.decimal;
import static com.hrms.modules.leave.util.LeaveDecimalUtils.isZero;
import static com.hrms.modules.leave.util.LeaveDecimalUtils.maxZero;
import static com.hrms.modules.leave.util.LeaveDecimalUtils.scale;

@Service
@RequiredArgsConstructor
public class LeaveLedgerWriteService {

    private final LeaveBalanceRepository leaveBalanceRepository;
    private final LeaveLedgerRepository leaveLedgerRepository;

    @Transactional(transactionManager = "tenantTransactionManager", propagation = Propagation.MANDATORY)
    public void recordOpeningBalance(LeaveBalanceEntity balance, UUID tenantId, String referenceId) {
        if (isZero(balance.getRemaining())) {
            return;
        }
        saveLedgerEntry(balance, tenantId, balance.getRemaining(), LeaveLedgerReason.POLICY_ADJUSTMENT, referenceId);
    }

    @Transactional(transactionManager = "tenantTransactionManager", propagation = Propagation.MANDATORY)
    public LeaveBalanceEntity applyApprovedLeave(LeaveBalanceEntity balance, UUID tenantId, int daysRequested, String referenceId) {
        BigDecimal leaveDays = decimal(daysRequested);
        balance.setUsed(scale(balance.getUsed()).add(leaveDays));
        balance.setRemaining(scale(balance.getRemaining()).subtract(leaveDays));
        return saveBalanceAndLedger(balance, tenantId, leaveDays.negate(), LeaveLedgerReason.APPLIED, referenceId);
    }

    @Transactional(transactionManager = "tenantTransactionManager", propagation = Propagation.MANDATORY)
    public LeaveBalanceEntity applyCancelledLeave(LeaveBalanceEntity balance, UUID tenantId, int daysRequested, String referenceId) {
        BigDecimal leaveDays = decimal(daysRequested);
        balance.setUsed(maxZero(scale(balance.getUsed()).subtract(leaveDays)));
        balance.setRemaining(scale(balance.getRemaining()).add(leaveDays));
        return saveBalanceAndLedger(balance, tenantId, leaveDays, LeaveLedgerReason.CANCELLED, referenceId);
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
        BigDecimal accrualValue = decimal(accrual);
        balance.setTotal(scale(balance.getTotal()).add(accrualValue));
        balance.setRemaining(scale(balance.getRemaining()).add(accrualValue));
        balance.setLastAccrualOn(lastAccrualOn);
        if (lastCarryForwardYear != null) {
            balance.setLastCarryForwardYear(lastCarryForwardYear);
        }
        return saveBalanceAndLedger(balance, tenantId, accrualValue, LeaveLedgerReason.ACCRUAL, referenceId);
    }

    @Transactional(transactionManager = "tenantTransactionManager", propagation = Propagation.MANDATORY)
    public LeaveBalanceEntity applyPolicyAdjustment(LeaveBalanceEntity balance, UUID tenantId, int delta, String referenceId) {
        return applyPolicyAdjustment(balance, tenantId, decimal(delta), referenceId);
    }

    @Transactional(transactionManager = "tenantTransactionManager", propagation = Propagation.MANDATORY)
    public LeaveBalanceEntity applyPolicyAdjustment(
            LeaveBalanceEntity balance,
            UUID tenantId,
            BigDecimal delta,
            String referenceId
    ) {
        return saveBalanceAndLedger(balance, tenantId, delta, LeaveLedgerReason.POLICY_ADJUSTMENT, referenceId);
    }

    private LeaveBalanceEntity saveBalanceAndLedger(
            LeaveBalanceEntity balance,
            UUID tenantId,
            BigDecimal changeValue,
            LeaveLedgerReason reason,
            String referenceId
    ) {
        if (balance.getId() == null) {
            balance.setId(UUID.randomUUID());
        }

        LeaveBalanceEntity savedBalance = leaveBalanceRepository.save(balance);
        if (!isZero(changeValue)) {
            saveLedgerEntry(savedBalance, tenantId, changeValue, reason, referenceId);
        }
        return savedBalance;
    }

    private void saveLedgerEntry(
            LeaveBalanceEntity balance,
            UUID tenantId,
            BigDecimal changeValue,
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
}
