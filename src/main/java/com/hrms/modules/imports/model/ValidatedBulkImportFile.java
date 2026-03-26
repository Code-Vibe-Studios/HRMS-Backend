package com.hrms.modules.imports.model;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record ValidatedBulkImportFile(
        int totalRows,
        Map<String, UserImportRecord> userRecordsByEmail,
        Map<String, Map<LocalDate, List<Integer>>> rowNumbersByEmailAndMonth,
        List<ImportValidationIssue> issues
) {

    public int uniqueUserCount() {
        return userRecordsByEmail.size();
    }

    public Set<String> emails() {
        return userRecordsByEmail.keySet();
    }
}
