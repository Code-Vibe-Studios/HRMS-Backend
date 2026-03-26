package com.hrms.modules.imports.service;

import com.hrms.common.enums.LeaveLedgerReason;
import com.hrms.common.exception.ApiException;
import com.hrms.modules.imports.model.LeaveLedgerImportRecord;
import com.hrms.modules.leave.entity.LeaveLedgerEntity;
import com.hrms.modules.leave.entity.LeaveTypeEntity;
import com.hrms.modules.leave.repository.LeaveLedgerRepository;
import com.hrms.modules.leave.repository.LeaveTypeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.hrms.modules.leave.util.LeaveDecimalUtils.isZero;
import static com.hrms.modules.leave.util.LeaveDecimalUtils.scale;

@Service
@RequiredArgsConstructor
public class BulkImportLeaveLedgerService {

    private final LeaveLedgerRepository leaveLedgerRepository;
    private final LeaveTypeRepository leaveTypeRepository;

    @Value("${app.imports.default-leave-type-name:Casual Leave}")
    private String defaultLeaveTypeName;

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public UUID resolveDefaultLeaveTypeId() {
        LeaveTypeEntity configuredType = leaveTypeRepository.findByNameIgnoreCase(defaultLeaveTypeName)
                .filter(LeaveTypeEntity::isActive)
                .orElse(null);
        if (configuredType != null) {
            return configuredType.getId();
        }

        return leaveTypeRepository.findAllByIsActiveTrueOrderByNameAsc()
                .stream()
                .findFirst()
                .map(LeaveTypeEntity::getId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "No active leave type is configured for imports"));
    }

    @Transactional(transactionManager = "tenantTransactionManager")
    public int upsertBatch(UUID batchId, UUID tenantId, UUID leaveTypeId, List<LeaveLedgerImportRecord> records) {
        if (records == null || records.isEmpty()) {
            return 0;
        }

        Map<LedgerKey, LeaveLedgerEntity> existingByKey = leaveLedgerRepository
                .findAllByUserIdInAndLeaveTypeIdAndImportMonthInAndReason(
                        records.stream().map(LeaveLedgerImportRecord::userId).distinct().toList(),
                        leaveTypeId,
                        records.stream().map(LeaveLedgerImportRecord::importMonth).distinct().toList(),
                        LeaveLedgerReason.IMPORT
                ).stream()
                .collect(LinkedHashMap::new,
                        (map, ledger) -> map.put(new LedgerKey(ledger.getUserId(), ledger.getImportMonth()), ledger),
                        Map::putAll);

        List<LeaveLedgerEntity> toSave = records.stream()
                .filter(record -> !isZero(record.leaveDays()))
                .map(record -> buildLedger(batchId, tenantId, leaveTypeId, record, existingByKey))
                .toList();

        if (!toSave.isEmpty()) {
            leaveLedgerRepository.saveAll(toSave);
        }
        return toSave.size();
    }

    private LeaveLedgerEntity buildLedger(
            UUID batchId,
            UUID tenantId,
            UUID leaveTypeId,
            LeaveLedgerImportRecord record,
            Map<LedgerKey, LeaveLedgerEntity> existingByKey
    ) {
        LeaveLedgerEntity existing = existingByKey.get(new LedgerKey(record.userId(), record.importMonth()));
        if (existing != null && existing.getBatchId() != null && !batchId.equals(existing.getBatchId())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Leave usage is already imported for user %s and month %s".formatted(record.userId(), record.importMonth())
            );
        }

        LeaveLedgerEntity ledger = existing != null ? existing : LeaveLedgerEntity.builder()
                .id(UUID.randomUUID())
                .tenantId(tenantId)
                .userId(record.userId())
                .leaveTypeId(leaveTypeId)
                .importMonth(record.importMonth())
                .createdAt(record.importMonth()
                        .withDayOfMonth(record.importMonth().lengthOfMonth())
                        .atStartOfDay()
                        .toInstant(ZoneOffset.UTC))
                .build();

        ledger.setBatchId(batchId);
        ledger.setChangeValue(scale(record.leaveDays()).negate());
        ledger.setReason(LeaveLedgerReason.IMPORT);
        ledger.setReferenceId(batchId.toString());
        ledger.setImportMonth(record.importMonth());
        return ledger;
    }

    private record LedgerKey(String userId, LocalDate importMonth) {
    }
}
