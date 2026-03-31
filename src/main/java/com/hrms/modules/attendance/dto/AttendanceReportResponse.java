package com.hrms.modules.attendance.dto;

import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDate;

@Builder
public record AttendanceReportResponse(
        LocalDate fromDate,
        LocalDate toDate,
        long present,
        long absent,
        long halfDay,
        long total,
        BigDecimal effectivePresent,
        String userFullName
) {
}
