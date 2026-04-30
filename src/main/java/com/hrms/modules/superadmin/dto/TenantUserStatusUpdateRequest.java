package com.hrms.modules.superadmin.dto;

import com.hrms.common.enums.UserStatus;
import jakarta.validation.constraints.NotNull;

public record TenantUserStatusUpdateRequest(
        @NotNull(message = "status is required")
        UserStatus status
) {
}
