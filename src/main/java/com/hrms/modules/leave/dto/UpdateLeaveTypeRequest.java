package com.hrms.modules.leave.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record UpdateLeaveTypeRequest(
        @Size(max = 100, message = "Leave type name cannot exceed 100 characters")
        String name,

        @Min(value = 0, message = "annualLimit cannot be negative")
        Integer annualLimit,

        Boolean isActive
) {
}
