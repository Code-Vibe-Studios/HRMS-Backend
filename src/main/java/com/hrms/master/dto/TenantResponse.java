package com.hrms.master.dto;

import com.hrms.common.enums.TenantStatus;
import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

@Builder
public record TenantResponse(
        UUID id,
        String name,
        String tenantCode,
        String databaseName,
        TenantStatus status,
        String tenantLogoUrl,
        String logoUrl,
        String companyLogoUrl,
        Instant createdAt,
        Instant updatedAt,
        Instant deactivatedAt,
        Instant deletedAt,
        String adminUserId,
        String adminEmail
) {
}
