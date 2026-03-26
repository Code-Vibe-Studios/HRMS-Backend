package com.hrms.modules.imports.model;

import com.hrms.common.enums.Role;

import java.time.LocalDate;
import java.time.YearMonth;

public record BulkImportRow(
        int rowNumber,
        String fullName,
        String email,
        LocalDate joiningDate,
        Role role,
        String designation,
        YearMonth month,
        int present,
        int absent,
        int halfDay,
        int total
) {
}
