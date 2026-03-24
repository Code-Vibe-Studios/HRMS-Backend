package com.hrms.modules.leave.dto;

import lombok.Builder;

import java.util.UUID;

@Builder
public record LeaveBalanceResponse(
        UUID leaveTypeId,
        String leaveTypeName,
        Integer total,
        Integer used,
        Integer remaining
) {
}
