package com.hrms.modules.leave.service;

import com.hrms.common.enums.LeaveLedgerReason;
import com.hrms.modules.leave.entity.LeaveBalanceEntity;
import com.hrms.modules.leave.entity.LeaveLedgerEntity;
import com.hrms.modules.leave.repository.LeaveBalanceRepository;
import com.hrms.modules.leave.repository.LeaveLedgerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.hrms.modules.leave.util.LeaveDecimalUtils.ZERO;
import static com.hrms.modules.leave.util.LeaveDecimalUtils.maxZero;
import static com.hrms.modules.leave.util.LeaveDecimalUtils.scale;

@Service
@RequiredArgsConstructor
public class LeaveBalanceReconciliationService {

    private final LeaveLedgerRepository leaveLedgerRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;

    @Transactional(transactionManager = "tenantTransactionManager")
    public void reconcileBalancesForUsers(Collection<String> userIds, Collection<UUID> leaveTypeIds) {
        if (userIds == null || userIds.isEmpty() || leaveTypeIds == null || leaveTypeIds.isEmpty()) {
            return;
        }

        List<String> distinctUserIds = userIds.stream().distinct().toList();
        List<UUID> distinctLeaveTypeIds = leaveTypeIds.stream().distinct().toList();

        Map<BalanceKey, LeaveBalanceEntity> balancesByKey = leaveBalanceRepository.findAllByUserIdInAndLeaveTypeIdIn(
                        distinctUserIds,
                        distinctLeaveTypeIds
                ).stream()
                .collect(LinkedHashMap::new,
                        (map, balance) -> map.put(new BalanceKey(balance.getUserId(), balance.getLeaveTypeId()), balance),
                        Map::putAll);

        Map<BalanceKey, BalanceTotals> totalsByKey = new LinkedHashMap<>();
        for (LeaveLedgerEntity ledger : leaveLedgerRepository.findAllByUserIdInAndLeaveTypeIdIn(distinctUserIds, distinctLeaveTypeIds)) {
            BalanceKey key = new BalanceKey(ledger.getUserId(), ledger.getLeaveTypeId());
            BalanceTotals totals = totalsByKey.computeIfAbsent(key, ignored -> new BalanceTotals());
            BigDecimal change = scale(ledger.getChangeValue());

            switch (ledger.getReason()) {
                case ACCRUAL, POLICY_ADJUSTMENT -> totals.total = totals.total.add(change);
                case APPLIED, IMPORT -> totals.used = totals.used.add(change.abs());
                case CANCELLED -> totals.used = maxZero(totals.used.subtract(change));
            }
        }

        Map<BalanceKey, LeaveBalanceEntity> toSave = new LinkedHashMap<>();
        for (BalanceKey key : totalsByKey.keySet()) {
            LeaveBalanceEntity balance = balancesByKey.getOrDefault(
                    key,
                    LeaveBalanceEntity.builder()
                            .id(UUID.randomUUID())
                            .userId(key.userId())
                            .leaveTypeId(key.leaveTypeId())
                            .build()
            );

            BalanceTotals totals = totalsByKey.get(key);
            balance.setTotal(scale(totals.total));
            balance.setUsed(scale(totals.used));
            balance.setRemaining(scale(totals.total.subtract(totals.used)));
            toSave.put(key, balance);
        }

        if (!toSave.isEmpty()) {
            leaveBalanceRepository.saveAll(toSave.values());
        }
    }

    private record BalanceKey(String userId, UUID leaveTypeId) {
    }

    private static final class BalanceTotals {
        private BigDecimal total = ZERO;
        private BigDecimal used = ZERO;
    }
}
