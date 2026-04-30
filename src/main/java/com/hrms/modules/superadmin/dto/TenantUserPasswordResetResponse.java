package com.hrms.modules.superadmin.dto;

import lombok.Builder;

@Builder
public record TenantUserPasswordResetResponse(
        String message,
        String temporaryPassword,
        TenantUserResponse user
) {
}
