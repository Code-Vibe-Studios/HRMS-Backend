package com.hrms.modules.leave.dto;

import com.hrms.common.enums.LeaveStatus;
import jakarta.validation.constraints.NotNull;

public record LeaveStatusUpdateRequest(
        @NotNull(message = "Status is required")
        LeaveStatus status
) {
}
