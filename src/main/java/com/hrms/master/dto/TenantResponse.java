package com.hrms.master.dto;

import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

@Builder
public record TenantResponse(
        UUID id,
        String name,
        String tenantCode,
        String databaseName,
        Instant createdAt,
        String adminUserId,
        String adminEmail
) {
}
