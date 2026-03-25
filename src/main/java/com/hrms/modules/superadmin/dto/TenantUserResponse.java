package com.hrms.modules.superadmin.dto;

import com.hrms.common.enums.Role;
import lombok.Builder;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Builder
public record TenantUserResponse(
        String id,
        String email,
        String fullName,
        UUID tenantId,
        Role role,
        String designation,
        LocalDate joiningDate,
        boolean isFirstLogin,
        Instant createdAt
) {
}
