package com.hrms.modules.attendance.dto;

import lombok.Builder;

@Builder
public record AttendanceReportResponse(
        long present,
        long halfDay,
        long absent,
        long total
) {
}
