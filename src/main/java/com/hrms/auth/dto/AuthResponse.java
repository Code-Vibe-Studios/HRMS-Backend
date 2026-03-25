package com.hrms.auth.dto;

import com.hrms.common.enums.Role;
import lombok.Builder;

import java.util.UUID;

@Builder
public record AuthResponse(
        String token,
        String userId,
        String email,
        String fullName,
        Role role,
        UUID tenantId,
        String databaseName,
        boolean isFirstLogin,
        boolean mustChangePassword
) {
}
