package com.hrms.modules.leave.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record LeaveBalanceOverrideRequest(
        @NotNull(message = "leaveTypeId is required")
        UUID leaveTypeId,

        @NotNull(message = "total is required")
        @Min(value = 0, message = "total cannot be negative")
        Integer total,

        @NotNull(message = "used is required")
        @Min(value = 0, message = "used cannot be negative")
        Integer used
) {
}
