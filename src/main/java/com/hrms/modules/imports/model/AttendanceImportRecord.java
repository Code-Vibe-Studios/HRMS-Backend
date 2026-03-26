package com.hrms.modules.imports.model;

import java.time.LocalDate;

public record AttendanceImportRecord(
        int rowNumber,
        String userId,
        LocalDate month,
        int present,
        int absent,
        int halfDay,
        int total
) {
}
