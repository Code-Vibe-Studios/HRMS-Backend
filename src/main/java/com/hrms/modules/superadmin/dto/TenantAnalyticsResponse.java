package com.hrms.modules.superadmin.dto;

import com.hrms.common.enums.TenantStatus;
import lombok.Builder;

import java.util.UUID;

@Builder
public record TenantAnalyticsResponse(
        UUID tenantId,
        String tenantName,
        String tenantCode,
        TenantStatus status,
        String tenantLogoUrl,
        String logoUrl,
        String companyLogoUrl,
        Long totalUsers,
        Long adminCount,
        Long hrCount,
        Long employeeCount
) {
}
