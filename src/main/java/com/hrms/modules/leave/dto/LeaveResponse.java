package com.hrms.modules.leave.dto;

import com.hrms.common.enums.LeaveStatus;
import lombok.Builder;

import java.time.LocalDate;
import java.util.UUID;

@Builder
public record LeaveResponse(
        UUID id,
        String userId,
        String assignedToUserId,
        UUID leaveTypeId,
        LocalDate fromDate,
        LocalDate toDate,
        Integer daysRequested,
        Boolean lop,
        LeaveStatus status
) {
}
