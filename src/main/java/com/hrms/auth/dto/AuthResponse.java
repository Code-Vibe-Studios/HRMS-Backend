package com.hrms.auth.dto;

import com.hrms.common.enums.Role;

import java.util.UUID;

public record AuthResponse(
        String token,
        String userId,
        String email,
        String fullName,
        Role role,
        UUID tenantId,
        String tenantCode,
        String databaseName,
        String tenantLogoUrl,
        String logoUrl,
        String companyLogoUrl,
        boolean isFirstLogin,
        boolean mustChangePassword
) {
}
