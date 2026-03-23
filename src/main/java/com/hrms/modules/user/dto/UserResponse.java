package com.hrms.modules.user.dto;

import com.hrms.common.enums.Role;
import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

@Builder
public record UserResponse(
        String id,
        String email,
        UUID tenantId,
        Role role,
        String designation,
        boolean isFirstLogin,
        Instant createdAt
) {
}
