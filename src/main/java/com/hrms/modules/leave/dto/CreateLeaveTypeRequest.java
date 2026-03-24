package com.hrms.modules.leave.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateLeaveTypeRequest(
        @NotBlank(message = "Leave type name is required")
        String name,

        @NotNull(message = "annualLimit is required")
        @Min(value = 0, message = "annualLimit cannot be negative")
        Integer annualLimit,

        Boolean isActive
) {
}
