package com.hrms.modules.imports.service;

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

@Service
@RequiredArgsConstructor
public class BulkImportValidationService {

    private final BulkImportExcelParser bulkImportExcelParser;
    private final BulkImportRowMapper bulkImportRowMapper;

    public ValidatedBulkImportFile validate(Path filePath) {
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

        return new ValidatedBulkImportFile(
                totalRows[0],
                userRecordsByEmail,
                rowNumbersByEmailAndMonth,
                List.copyOf(issues)
        );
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
