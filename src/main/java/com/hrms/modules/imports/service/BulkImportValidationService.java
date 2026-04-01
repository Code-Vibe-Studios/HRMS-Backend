package com.hrms.modules.imports.service;

import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.UserRepository;
import com.hrms.modules.imports.model.BulkImportRow;
import com.hrms.modules.imports.model.ImportValidationIssue;
import com.hrms.modules.imports.model.UserImportRecord;
import com.hrms.modules.imports.model.ValidatedBulkImportFile;
import com.hrms.modules.imports.parser.BulkImportExcelParser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BulkImportValidationService {

    private static final int MAX_UNIQUE_USERS = 100;

    private final BulkImportExcelParser bulkImportExcelParser;
    private final BulkImportRowMapper bulkImportRowMapper;
    private final UserRepository userRepository;

    public ValidatedBulkImportFile validate(Path filePath, UUID tenantId) {
        Map<String, UserImportRecord> userRecordsByEmail = new LinkedHashMap<>();
        Map<String, Map<LocalDate, List<Integer>>> rowNumbersByEmailAndMonth = new LinkedHashMap<>();
        List<ImportValidationIssue> issues = new ArrayList<>();
        int[] totalRows = new int[]{0};

        try {
            bulkImportExcelParser.parse(filePath, rawRow -> {
                BulkImportRow row;
                try {
                    row = bulkImportRowMapper.map(rawRow);
                } catch (IllegalArgumentException exception) {
                    issues.add(new ImportValidationIssue(rawRow.rowNumber(), exception.getMessage()));
                    return;
                }

                totalRows[0]++;
                mergeUserRecord(row, userRecordsByEmail, issues);
                registerRow(row, rowNumbersByEmailAndMonth, issues);
            });
        } catch (IllegalArgumentException exception) {
            issues.add(new ImportValidationIssue(null, exception.getMessage()));
        }

        if (totalRows[0] == 0 && issues.isEmpty()) {
            issues.add(new ImportValidationIssue(null, "The import file does not contain any data rows"));
        }

        if (userRecordsByEmail.size() > MAX_UNIQUE_USERS) {
            issues.add(new ImportValidationIssue(null, "Bulk upload supports a maximum of 100 users per file"));
        }

        validateAgainstExistingUsers(tenantId, userRecordsByEmail, rowNumbersByEmailAndMonth, issues);

        return new ValidatedBulkImportFile(
                totalRows[0],
                userRecordsByEmail,
                rowNumbersByEmailAndMonth,
                List.copyOf(issues)
        );
    }

    private void validateAgainstExistingUsers(
            UUID tenantId,
            Map<String, UserImportRecord> userRecordsByEmail,
            Map<String, Map<LocalDate, List<Integer>>> rowNumbersByEmailAndMonth,
            List<ImportValidationIssue> issues
    ) {
        if (tenantId == null || userRecordsByEmail.isEmpty()) {
            return;
        }

        Map<String, UserEntity> existingUsersByEmail = userRepository.findAllByTenantIdAndEmailIn(tenantId, userRecordsByEmail.keySet())
                .stream()
                .collect(LinkedHashMap::new, (map, user) -> map.put(user.getEmail().toLowerCase(), user), Map::putAll);

        for (Map.Entry<String, UserImportRecord> entry : userRecordsByEmail.entrySet()) {
            UserEntity existingUser = existingUsersByEmail.get(entry.getKey());
            if (existingUser == null) {
                continue;
            }

            UserImportRecord importedUser = entry.getValue();
            boolean conflictingDetails = !existingUser.getFullName().trim().equals(importedUser.fullName().trim())
                    || !existingUser.getDesignation().trim().equals(importedUser.designation().trim())
                    || !existingUser.getJoiningDate().equals(importedUser.joiningDate())
                    || existingUser.getRole() != importedUser.role();

            if (!conflictingDetails) {
                continue;
            }

            rowNumbersByEmailAndMonth.getOrDefault(entry.getKey(), Map.of())
                    .values()
                    .stream()
                    .flatMap(List::stream)
                    .forEach(rowNumber -> issues.add(new ImportValidationIssue(
                            rowNumber,
                            "Existing user details do not match imported data for email " + entry.getKey()
                    )));
        }
    }

    private void mergeUserRecord(
            BulkImportRow row,
            Map<String, UserImportRecord> userRecordsByEmail,
            List<ImportValidationIssue> issues
    ) {
        UserImportRecord currentRecord = new UserImportRecord(
                row.fullName(),
                row.email(),
                row.joiningDate(),
                row.role(),
                row.designation()
        );

        UserImportRecord existingRecord = userRecordsByEmail.get(row.email());
        if (existingRecord == null) {
            userRecordsByEmail.put(row.email(), currentRecord);
            return;
        }

        if (!existingRecord.equals(currentRecord)) {
            issues.add(new ImportValidationIssue(
                    row.rowNumber(),
                    "Conflicting user details found for email " + row.email()
            ));
        }
    }

    private void registerRow(
            BulkImportRow row,
            Map<String, Map<LocalDate, List<Integer>>> rowNumbersByEmailAndMonth,
            List<ImportValidationIssue> issues
    ) {
        LocalDate month = row.month().atDay(1);
        List<Integer> rowNumbers = rowNumbersByEmailAndMonth
                .computeIfAbsent(row.email(), ignored -> new LinkedHashMap<>())
                .computeIfAbsent(month, ignored -> new ArrayList<>());

        if (!rowNumbers.isEmpty()) {
            issues.add(new ImportValidationIssue(
                    row.rowNumber(),
                    "Duplicate import row found for email %s and month %s".formatted(row.email(), row.month())
            ));
        }
        rowNumbers.add(row.rowNumber());
    }
}
