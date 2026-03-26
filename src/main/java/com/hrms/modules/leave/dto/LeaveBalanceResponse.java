package com.hrms.modules.leave.dto;

import lombok.Builder;

import java.math.BigDecimal;
import java.util.UUID;

@Builder
public record LeaveBalanceResponse(
        UUID leaveTypeId,
        String leaveTypeName,
        BigDecimal total,
        BigDecimal used,
        BigDecimal remaining
) {
}
