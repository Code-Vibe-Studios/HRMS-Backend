package com.hrms.modules.leave.dto;

import com.hrms.common.enums.AccrualType;
import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

@Builder
public record LeavePolicyResponse(
        UUID id,
        UUID tenantId,
        UUID leaveTypeId,
        String leaveTypeName,
        AccrualType accrualType,
        Integer accrualRate,
        Integer maxCarryForward,
        Boolean allowNegative,
        Integer probationMonths,
        Instant createdAt,
        Instant updatedAt
) {
}
