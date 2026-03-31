package com.hrms.modules.attendance.dto;

public record AttendanceDaywiseExportRow(
        String date,
        String employeeName,
        String email,
        long present,
        long absent,
        long halfDay,
        long total
) {
}
