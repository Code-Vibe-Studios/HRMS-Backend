package com.hrms.modules.imports.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record LeaveLedgerImportRecord(
        int rowNumber,
        String userId,
        LocalDate importMonth,
        BigDecimal leaveDays
) {
}
