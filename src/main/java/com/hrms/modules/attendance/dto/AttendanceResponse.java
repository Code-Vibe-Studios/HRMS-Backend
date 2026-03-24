package com.hrms.modules.attendance.dto;

import com.hrms.common.enums.AttendanceStatus;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Builder
public record AttendanceResponse(
        UUID id,
        String userId,
        LocalDate date,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime clockInTime,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime clockOutTime,
        BigDecimal workedHours,
        AttendanceStatus status
) {
}
