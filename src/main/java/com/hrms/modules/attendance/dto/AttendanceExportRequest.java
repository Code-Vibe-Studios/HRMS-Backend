package com.hrms.modules.attendance.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record AttendanceExportRequest(
        @NotNull LocalDate fromDate,
        @NotNull LocalDate toDate,
        String userId
) {
}
