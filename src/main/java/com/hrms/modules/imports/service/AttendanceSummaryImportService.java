package com.hrms.modules.imports.service;

import com.hrms.common.exception.ApiException;
import com.hrms.modules.attendance.entity.AttendanceSummaryEntity;
import com.hrms.modules.attendance.repository.AttendanceSummaryRepository;
import com.hrms.modules.imports.model.AttendanceImportRecord;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AttendanceSummaryImportService {

    private final AttendanceSummaryRepository attendanceSummaryRepository;

    @Transactional(transactionManager = "tenantTransactionManager")
    public int upsertBatch(UUID batchId, List<AttendanceImportRecord> records) {
        if (records == null || records.isEmpty()) {
            return 0;
        }

        Map<AttendanceKey, AttendanceSummaryEntity> existingByKey = attendanceSummaryRepository.findAllByUserIdInAndMonthIn(
                        records.stream().map(AttendanceImportRecord::userId).distinct().toList(),
                        records.stream().map(AttendanceImportRecord::month).distinct().toList()
                ).stream()
                .collect(LinkedHashMap::new,
                        (map, summary) -> map.put(new AttendanceKey(summary.getUserId(), summary.getMonth()), summary),
                        Map::putAll);

        List<AttendanceSummaryEntity> summaries = records.stream()
                .map(record -> buildSummary(batchId, record, existingByKey))
                .toList();

        attendanceSummaryRepository.saveAll(summaries);
        return records.size();
    }

    private AttendanceSummaryEntity buildSummary(
            UUID batchId,
            AttendanceImportRecord record,
            Map<AttendanceKey, AttendanceSummaryEntity> existingByKey
    ) {
        AttendanceSummaryEntity existing = existingByKey.get(new AttendanceKey(record.userId(), record.month()));
        if (existing != null && !batchId.equals(existing.getBatchId())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Attendance summary already exists for user %s and month %s".formatted(record.userId(), record.month())
            );
        }

        AttendanceSummaryEntity summary = existing != null ? existing : AttendanceSummaryEntity.builder()
                .id(UUID.randomUUID())
                .userId(record.userId())
                .month(record.month())
                .build();

        summary.setPresentCount(record.present());
        summary.setAbsentCount(record.absent());
        summary.setHalfDayCount(record.halfDay());
        summary.setTotalCount(record.total());
        summary.setBatchId(batchId);
        return summary;
    }

    private record AttendanceKey(String userId, LocalDate month) {
    }
}
