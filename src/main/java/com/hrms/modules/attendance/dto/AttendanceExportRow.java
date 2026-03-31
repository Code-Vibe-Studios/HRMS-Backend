package com.hrms.modules.attendance.dto;

public record AttendanceExportRow(
        String employeeName,
        String email,
        String month,
        long present,
        long absent,
        long halfDay,
        long total
) {
}
