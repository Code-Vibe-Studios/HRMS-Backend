package com.hrms.modules.attendance.dto;

import com.hrms.common.enums.AttendanceStatus;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Builder
public record AttendanceResponse(
        UUID id,
        String userId,
        LocalDate attendanceDate,
        LocalDateTime clockIn,
        LocalDateTime clockOut,
        BigDecimal workedHours,
        AttendanceStatus status
) {
}
