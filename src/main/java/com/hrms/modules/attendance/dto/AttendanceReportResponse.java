package com.hrms.modules.attendance.dto;

import lombok.Builder;

import java.math.BigDecimal;

@Builder
public record AttendanceReportResponse(
        String month,
        long present,
        long absent,
        long halfDay,
        long total,
        BigDecimal effectivePresent,
        String userFullName
) {
}
