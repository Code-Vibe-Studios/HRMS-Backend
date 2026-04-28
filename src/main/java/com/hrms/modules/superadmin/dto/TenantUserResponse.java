package com.hrms.modules.superadmin.dto;

import com.hrms.common.enums.Role;
import com.hrms.common.enums.UserStatus;
import lombok.Builder;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Builder
public record TenantUserResponse(
        String id,
        String name,
        String email,
        Role role,
        UserStatus status,
        String employeeId,
        String fullName,
        UUID tenantId,
        String designation,
        LocalDate joiningDate,
        boolean isFirstLogin,
        Instant createdAt
) {
}
