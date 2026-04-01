package com.hrms.modules.user.service;

import com.hrms.common.enums.Role;

import java.time.LocalDate;
import java.util.UUID;

public record UserProvisioningRequest(
        UUID tenantId,
        String tenantCode,
        String tenantDatabaseName,
        Role actorRole,
        String email,
        String fullName,
        String password,
        Role role,
        LocalDate joiningDate,
        String designation
) {
}
