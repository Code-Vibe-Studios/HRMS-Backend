package com.hrms.modules.attendance.dto;

import com.hrms.common.enums.AttendanceStatus;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Builder
public record AttendanceResponse(
        UUID id,
        String userId,
        LocalDate date,
        Instant clockInTime,
        Instant clockOutTime,
        BigDecimal workedHours,
        AttendanceStatus status
) {
}
