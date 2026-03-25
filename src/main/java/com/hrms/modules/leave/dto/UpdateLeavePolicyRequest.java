package com.hrms.modules.leave.dto;

import com.hrms.common.enums.AccrualType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

public record UpdateLeavePolicyRequest(
        @NotNull(message = "leaveTypeId is required")
        UUID leaveTypeId,

        @NotNull(message = "accrualType is required")
        AccrualType accrualType,

        @NotNull(message = "accrualRate is required")
        @PositiveOrZero(message = "accrualRate must be greater than or equal to 0")
        Integer accrualRate,

        @NotNull(message = "maxCarryForward is required")
        @PositiveOrZero(message = "maxCarryForward must be greater than or equal to 0")
        Integer maxCarryForward,

        @NotNull(message = "allowNegative is required")
        Boolean allowNegative,

        @NotNull(message = "probationMonths is required")
        @PositiveOrZero(message = "probationMonths must be greater than or equal to 0")
        Integer probationMonths
) {
}
