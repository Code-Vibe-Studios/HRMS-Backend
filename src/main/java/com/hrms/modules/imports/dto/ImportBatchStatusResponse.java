package com.hrms.modules.imports.dto;

import com.hrms.modules.imports.model.ImportBatchStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ImportBatchStatusResponse(
        boolean success,
        UUID batchId,
        String fileName,
        ImportBatchStatus status,
        Instant uploadedAt,
        Instant completedAt,
        Integer totalRows,
        Integer uniqueUserCount,
        Integer createdUserCount,
        Integer reusedUserCount,
        Integer attendanceRecordCount,
        Integer leaveLedgerRecordCount,
        Integer errorCount,
        String failureMessage,
        List<ImportBatchErrorResponse> errors
) {
}
