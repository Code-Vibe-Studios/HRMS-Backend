package com.hrms.modules.superadmin.dto;

import lombok.Builder;

import java.util.UUID;

@Builder
public record TenantAnalyticsResponse(
        UUID tenantId,
        String tenantName,
        String tenantCode,
        Long totalUsers,
        Long adminCount,
        Long hrCount,
        Long employeeCount
) {
}
