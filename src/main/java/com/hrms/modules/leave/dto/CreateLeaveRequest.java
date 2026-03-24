package com.hrms.modules.leave.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.UUID;

public record CreateLeaveRequest(
        @NotNull(message = "From date is required")
        LocalDate fromDate,

        @NotNull(message = "To date is required")
        LocalDate toDate,

        @NotNull(message = "leaveTypeId is required")
        UUID leaveTypeId,

        @NotBlank(message = "Assigned leader userId is required")
        String assignedToUserId
) {
}
