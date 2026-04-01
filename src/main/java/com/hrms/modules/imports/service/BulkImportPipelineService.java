package com.hrms.modules.imports.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.LeaveLedgerReason;
import com.hrms.common.exception.ApiException;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.UserRepository;
import com.hrms.modules.attendance.entity.AttendanceSummaryEntity;
import com.hrms.modules.attendance.repository.AttendanceSummaryRepository;
import com.hrms.modules.imports.dto.ImportBatchStatusResponse;
import com.hrms.modules.imports.entity.ImportBatchEntity;
import com.hrms.modules.imports.model.AttendanceImportRecord;
import com.hrms.modules.imports.model.BulkImportRow;
import com.hrms.modules.imports.model.ImportBatchStatus;
import com.hrms.modules.imports.model.ImportValidationIssue;
import com.hrms.modules.imports.model.ImportedUserUpsertResult;
import com.hrms.modules.imports.model.LeaveLedgerImportRecord;
import com.hrms.modules.imports.model.ValidatedBulkImportFile;
import com.hrms.modules.imports.parser.BulkImportExcelParser;
import com.hrms.modules.leave.entity.LeaveLedgerEntity;
import com.hrms.modules.leave.repository.LeaveLedgerRepository;
import com.hrms.modules.leave.service.LeaveBalanceReconciliationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.hrms.modules.leave.util.LeaveDecimalUtils.decimal;

@Service
@RequiredArgsConstructor
public class BulkImportPipelineService {

    private static final int BATCH_SIZE = 100;

    private final ImportBatchService importBatchService;
    private final BulkImportValidationService bulkImportValidationService;
    private final BulkImportExcelParser bulkImportExcelParser;
    private final BulkImportRowMapper bulkImportRowMapper;
    private final BulkImportUserUpsertService bulkImportUserUpsertService;
    private final AttendanceSummaryImportService attendanceSummaryImportService;
    private final BulkImportLeaveLedgerService bulkImportLeaveLedgerService;
    private final LeaveBalanceReconciliationService leaveBalanceReconciliationService;
    private final UserRepository userRepository;
    private final AttendanceSummaryRepository attendanceSummaryRepository;
    private final LeaveLedgerRepository leaveLedgerRepository;

    public ImportBatchStatusResponse importFile(MultipartFile file) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        UUID tenantId = requireTenant(actor);
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "file is required");
        }

        Path tempFile = null;
        ImportBatchEntity batch = null;
        ImportBatchStatus currentStage = ImportBatchStatus.VALIDATING;

        try {
            TempUpload tempUpload = writeTempFile(file);
            tempFile = tempUpload.path();

            batch = importBatchService.prepareBatch(tenantId, resolveFileName(file), tempUpload.checksum());
            if (batch.getStatus() == ImportBatchStatus.COMPLETED) {
                return importBatchService.getStatus(tenantId, batch.getId());
            }

            ValidatedBulkImportFile validatedFile = bulkImportValidationService.validate(tempFile, tenantId);
            List<ImportValidationIssue> issues = new ArrayList<>(validatedFile.issues());

            UUID leaveTypeId = null;
            if (issues.isEmpty()) {
                leaveTypeId = validateTenantSide(batch.getId(), validatedFile, issues, tenantId);
            }

            if (!issues.isEmpty()) {
                return importBatchService.failBatch(
                        batch.getId(),
                        ImportBatchStatus.VALIDATING,
                        "Bulk import validation failed",
                        issues
                );
            }

            importBatchService.recordValidationSummary(batch.getId(), validatedFile.totalRows(), validatedFile.uniqueUserCount());

            currentStage = ImportBatchStatus.PROCESSING_USERS;
            importBatchService.updateStatus(batch.getId(), currentStage);
            ImportedUserUpsertResult userUpsertResult = bulkImportUserUpsertService.upsertUsers(
                    tenantId,
                    actor.databaseName(),
                    actor.role(),
                    validatedFile.userRecordsByEmail()
            );
            importBatchService.recordUserStage(batch.getId(), userUpsertResult.createdCount(), userUpsertResult.reusedCount());

            currentStage = ImportBatchStatus.PROCESSING_ATTENDANCE;
            importBatchService.updateStatus(batch.getId(), currentStage);
            int attendanceCount = importAttendance(tempFile, batch.getId(), userUpsertResult.userIdsByEmail());
            importBatchService.recordAttendanceStage(batch.getId(), attendanceCount);

            currentStage = ImportBatchStatus.PROCESSING_LEAVE_LEDGER;
            importBatchService.updateStatus(batch.getId(), currentStage);
            int leaveLedgerCount = importLeaveLedger(
                    tempFile,
                    batch.getId(),
                    tenantId,
                    leaveTypeId,
                    userUpsertResult.userIdsByEmail()
            );
            importBatchService.recordLeaveLedgerStage(batch.getId(), leaveLedgerCount);

            currentStage = ImportBatchStatus.RECONCILING;
            importBatchService.updateStatus(batch.getId(), currentStage);
            leaveBalanceReconciliationService.reconcileBalancesForUsers(
                    userUpsertResult.userIdsByEmail().values(),
                    List.of(leaveTypeId)
            );

            importBatchService.markCompleted(batch.getId());
            return importBatchService.getStatus(tenantId, batch.getId());
        } catch (ApiException exception) {
            if (batch != null) {
                return importBatchService.failBatch(
                        batch.getId(),
                        currentStage,
                        exception.getMessage(),
                        List.of(new ImportValidationIssue(null, exception.getMessage()))
                );
            }
            throw exception;
        } catch (Exception exception) {
            if (batch != null) {
                importBatchService.failBatch(
                        batch.getId(),
                        currentStage,
                        "Unexpected import failure",
                        List.of(new ImportValidationIssue(null, "Unexpected import failure"))
                );
            }
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected import failure");
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (Exception ignored) {
                    // No-op
                }
            }
        }
    }

    public ImportBatchStatusResponse getStatus(UUID batchId) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        return importBatchService.getStatus(requireTenant(actor), batchId);
    }

    private UUID validateTenantSide(
            UUID batchId,
            ValidatedBulkImportFile validatedFile,
            List<ImportValidationIssue> issues,
            UUID tenantId
    ) {
        UUID leaveTypeId;
        try {
            leaveTypeId = bulkImportLeaveLedgerService.resolveDefaultLeaveTypeId();
        } catch (ApiException exception) {
            issues.add(new ImportValidationIssue(null, exception.getMessage()));
            return null;
        }

        Map<String, UserEntity> existingUsersByEmail = userRepository.findAllByTenantIdAndEmailIn(tenantId, validatedFile.emails())
                .stream()
                .collect(LinkedHashMap::new, (map, user) -> map.put(user.getEmail().toLowerCase(), user), Map::putAll);

        if (existingUsersByEmail.isEmpty()) {
            return leaveTypeId;
        }

        List<String> userIds = existingUsersByEmail.values().stream().map(UserEntity::getId).distinct().toList();
        List<LocalDate> months = existingUsersByEmail.keySet().stream()
                .flatMap(email -> validatedFile.rowNumbersByEmailAndMonth().getOrDefault(email, Map.of()).keySet().stream())
                .distinct()
                .toList();

        for (AttendanceSummaryEntity summary : attendanceSummaryRepository.findAllByUserIdInAndMonthIn(userIds, months)) {
            if (!batchId.equals(summary.getBatchId())) {
                appendConflictIssues(
                        issues,
                        existingUsersByEmail,
                        validatedFile,
                        summary.getUserId(),
                        summary.getMonth(),
                        "Attendance summary already exists for this user and month"
                );
            }
        }

        for (LeaveLedgerEntity ledger : leaveLedgerRepository.findAllByUserIdInAndLeaveTypeIdAndImportMonthInAndReason(
                userIds,
                leaveTypeId,
                months,
                LeaveLedgerReason.IMPORT
        )) {
            if (ledger.getBatchId() != null && !batchId.equals(ledger.getBatchId())) {
                appendConflictIssues(
                        issues,
                        existingUsersByEmail,
                        validatedFile,
                        ledger.getUserId(),
                        ledger.getImportMonth(),
                        "Leave usage is already imported for this user and month"
                );
            }
        }

        return leaveTypeId;
    }

    private int importAttendance(Path filePath, UUID batchId, Map<String, String> userIdsByEmail) {
        List<AttendanceImportRecord> chunk = new ArrayList<>(BATCH_SIZE);
        int[] processedCount = new int[]{0};

        bulkImportExcelParser.parse(filePath, rawRow -> {
            BulkImportRow row = bulkImportRowMapper.map(rawRow);
            String userId = resolveUserId(userIdsByEmail, row.email());
            chunk.add(new AttendanceImportRecord(
                    row.rowNumber(),
                    userId,
                    row.month().atDay(1),
                    row.present(),
                    row.absent(),
                    row.halfDay(),
                    row.total()
            ));

            if (chunk.size() >= BATCH_SIZE) {
                processedCount[0] += attendanceSummaryImportService.upsertBatch(batchId, List.copyOf(chunk));
                chunk.clear();
            }
        });

        if (!chunk.isEmpty()) {
            processedCount[0] += attendanceSummaryImportService.upsertBatch(batchId, List.copyOf(chunk));
        }
        return processedCount[0];
    }

    private int importLeaveLedger(
            Path filePath,
            UUID batchId,
            UUID tenantId,
            UUID leaveTypeId,
            Map<String, String> userIdsByEmail
    ) {
        List<LeaveLedgerImportRecord> chunk = new ArrayList<>(BATCH_SIZE);
        int[] processedCount = new int[]{0};

        bulkImportExcelParser.parse(filePath, rawRow -> {
            BulkImportRow row = bulkImportRowMapper.map(rawRow);
            String userId = resolveUserId(userIdsByEmail, row.email());
            BigDecimal leaveDays = decimal(row.absent()).add(decimal(row.halfDay()).multiply(BigDecimal.valueOf(0.5)));

            chunk.add(new LeaveLedgerImportRecord(
                    row.rowNumber(),
                    userId,
                    row.month().atDay(1),
                    leaveDays
            ));

            if (chunk.size() >= BATCH_SIZE) {
                processedCount[0] += bulkImportLeaveLedgerService.upsertBatch(
                        batchId,
                        tenantId,
                        leaveTypeId,
                        List.copyOf(chunk)
                );
                chunk.clear();
            }
        });

        if (!chunk.isEmpty()) {
            processedCount[0] += bulkImportLeaveLedgerService.upsertBatch(batchId, tenantId, leaveTypeId, List.copyOf(chunk));
        }
        return processedCount[0];
    }

    private void appendConflictIssues(
            List<ImportValidationIssue> issues,
            Map<String, UserEntity> existingUsersByEmail,
            ValidatedBulkImportFile validatedFile,
            String userId,
            LocalDate month,
            String message
    ) {
        existingUsersByEmail.entrySet().stream()
                .filter(entry -> entry.getValue().getId().equals(userId))
                .findFirst()
                .map(Map.Entry::getKey)
                .ifPresent(email -> validatedFile.rowNumbersByEmailAndMonth()
                        .getOrDefault(email, Map.of())
                        .getOrDefault(month, List.of())
                        .forEach(rowNumber -> issues.add(new ImportValidationIssue(rowNumber, message))));
    }

    private String resolveUserId(Map<String, String> userIdsByEmail, String email) {
        String userId = userIdsByEmail.get(email);
        if (userId == null || userId.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Imported user could not be resolved for email " + email);
        }
        return userId;
    }

    private TempUpload writeTempFile(MultipartFile file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        Path tempFile = Files.createTempFile("hrms-bulk-import-", ".xlsx");

        try (InputStream inputStream = new DigestInputStream(file.getInputStream(), digest)) {
            Files.copy(inputStream, tempFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }

        return new TempUpload(tempFile, HexFormat.of().formatHex(digest.digest()));
    }

    private String resolveFileName(MultipartFile file) {
        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || originalFilename.isBlank()) {
            return "bulk-import.xlsx";
        }
        return originalFilename;
    }

    private UUID requireTenant(AuthenticatedUser actor) {
        if (actor.tenantId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Operation is only allowed for tenant users");
        }
        return actor.tenantId();
    }

    private record TempUpload(Path path, String checksum) {
    }
}
