package com.hrms.modules.imports.service;

import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.modules.imports.dto.ImportBatchErrorResponse;
import com.hrms.modules.imports.dto.ImportBatchStatusResponse;
import com.hrms.modules.imports.entity.ImportBatchEntity;
import com.hrms.modules.imports.entity.ImportBatchErrorEntity;
import com.hrms.modules.imports.model.ImportBatchStatus;
import com.hrms.modules.imports.model.ImportValidationIssue;
import com.hrms.modules.imports.repository.ImportBatchErrorRepository;
import com.hrms.modules.imports.repository.ImportBatchRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ImportBatchService {

    private final ImportBatchRepository importBatchRepository;
    private final ImportBatchErrorRepository importBatchErrorRepository;

    @Transactional(transactionManager = "tenantTransactionManager")
    public ImportBatchEntity prepareBatch(UUID tenantId, String fileName, String fileChecksum) {
        ImportBatchEntity existing = importBatchRepository.findByTenantIdAndFileChecksum(tenantId, fileChecksum)
                .orElse(null);
        if (existing != null && existing.getStatus() == ImportBatchStatus.COMPLETED) {
            return existing;
        }

        ImportBatchEntity batch = existing != null ? existing : ImportBatchEntity.builder()
                .id(UUID.randomUUID())
                .tenantId(tenantId)
                .fileName(fileName)
                .fileChecksum(fileChecksum)
                .build();

        if (existing != null) {
            importBatchErrorRepository.deleteAllByBatchId(existing.getId());
        }

        batch.setFileName(fileName);
        batch.setStatus(ImportBatchStatus.VALIDATING);
        batch.setTotalRows(0);
        batch.setUniqueUserCount(0);
        batch.setCreatedUserCount(0);
        batch.setReusedUserCount(0);
        batch.setAttendanceRecordCount(0);
        batch.setLeaveLedgerRecordCount(0);
        batch.setErrorCount(0);
        batch.setFailureMessage(null);
        batch.setCompletedAt(null);

        return importBatchRepository.save(batch);
    }

    @Transactional(transactionManager = "tenantTransactionManager")
    public void recordValidationSummary(UUID batchId, int totalRows, int uniqueUserCount) {
        ImportBatchEntity batch = getBatch(batchId);
        batch.setTotalRows(totalRows);
        batch.setUniqueUserCount(uniqueUserCount);
        importBatchRepository.save(batch);
    }

    @Transactional(transactionManager = "tenantTransactionManager")
    public void recordUserStage(UUID batchId, int createdCount, int reusedCount) {
        ImportBatchEntity batch = getBatch(batchId);
        batch.setCreatedUserCount(createdCount);
        batch.setReusedUserCount(reusedCount);
        importBatchRepository.save(batch);
    }

    @Transactional(transactionManager = "tenantTransactionManager")
    public void recordAttendanceStage(UUID batchId, int attendanceCount) {
        ImportBatchEntity batch = getBatch(batchId);
        batch.setAttendanceRecordCount(attendanceCount);
        importBatchRepository.save(batch);
    }

    @Transactional(transactionManager = "tenantTransactionManager")
    public void recordLeaveLedgerStage(UUID batchId, int leaveLedgerCount) {
        ImportBatchEntity batch = getBatch(batchId);
        batch.setLeaveLedgerRecordCount(leaveLedgerCount);
        importBatchRepository.save(batch);
    }

    @Transactional(transactionManager = "tenantTransactionManager")
    public void updateStatus(UUID batchId, ImportBatchStatus status) {
        ImportBatchEntity batch = getBatch(batchId);
        batch.setStatus(status);
        importBatchRepository.save(batch);
    }

    @Transactional(transactionManager = "tenantTransactionManager")
    public void markCompleted(UUID batchId) {
        ImportBatchEntity batch = getBatch(batchId);
        batch.setStatus(ImportBatchStatus.COMPLETED);
        batch.setCompletedAt(Instant.now());
        batch.setFailureMessage(null);
        importBatchRepository.save(batch);
    }

    @Transactional(transactionManager = "tenantTransactionManager")
    public ImportBatchStatusResponse failBatch(
            UUID batchId,
            ImportBatchStatus stage,
            String failureMessage,
            List<ImportValidationIssue> issues
    ) {
        ImportBatchEntity batch = getBatch(batchId);
        batch.setStatus(ImportBatchStatus.FAILED);
        batch.setFailureMessage(failureMessage);
        batch.setCompletedAt(Instant.now());
        importBatchErrorRepository.deleteAllByBatchId(batchId);

        List<ImportBatchErrorEntity> errorEntities = issues.stream()
                .map(issue -> ImportBatchErrorEntity.builder()
                        .id(UUID.randomUUID())
                        .batchId(batchId)
                        .stage(stage)
                        .rowNumber(issue.rowNumber())
                        .message(issue.message())
                        .build())
                .toList();

        if (!errorEntities.isEmpty()) {
            importBatchErrorRepository.saveAll(errorEntities);
        }

        batch.setErrorCount(errorEntities.size());
        importBatchRepository.save(batch);
        return toResponse(batch, errorEntities);
    }

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public ImportBatchStatusResponse getStatus(UUID tenantId, UUID batchId) {
        ImportBatchEntity batch = importBatchRepository.findByIdAndTenantId(batchId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Import batch not found"));
        return toResponse(batch, importBatchErrorRepository.findAllByBatchIdOrderByRowNumberAscCreatedAtAsc(batchId));
    }

    private ImportBatchEntity getBatch(UUID batchId) {
        return importBatchRepository.findById(batchId)
                .orElseThrow(() -> new ResourceNotFoundException("Import batch not found"));
    }

    private ImportBatchStatusResponse toResponse(ImportBatchEntity batch, List<ImportBatchErrorEntity> errors) {
        List<ImportBatchErrorResponse> errorResponses = errors.stream()
                .map(error -> new ImportBatchErrorResponse(
                        error.getStage().name(),
                        error.getRowNumber(),
                        error.getMessage()
                ))
                .toList();

        return new ImportBatchStatusResponse(
                batch.getStatus() != ImportBatchStatus.FAILED,
                batch.getId(),
                batch.getFileName(),
                batch.getStatus(),
                batch.getUploadedAt(),
                batch.getCompletedAt(),
                batch.getTotalRows(),
                batch.getUniqueUserCount(),
                batch.getCreatedUserCount(),
                batch.getReusedUserCount(),
                batch.getAttendanceRecordCount(),
                batch.getLeaveLedgerRecordCount(),
                batch.getErrorCount(),
                batch.getFailureMessage(),
                errorResponses
        );
    }
}
