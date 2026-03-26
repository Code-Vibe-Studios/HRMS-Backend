package com.hrms.modules.leave.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record LeaveBalanceOverrideRequest(
        @NotNull(message = "leaveTypeId is required")
        UUID leaveTypeId,

        @NotNull(message = "total is required")
        @DecimalMin(value = "0.00", message = "total cannot be negative")
        @Digits(integer = 8, fraction = 2, message = "total can have up to 2 decimal places")
        BigDecimal total,

        @NotNull(message = "used is required")
        @DecimalMin(value = "0.00", message = "used cannot be negative")
        @Digits(integer = 8, fraction = 2, message = "used can have up to 2 decimal places")
        BigDecimal used
) {
}
