package com.hrms.modules.superadmin.dto;

import lombok.Builder;

@Builder
public record SuperAdminStatsResponse(
        Long totalTenants,
        Long totalUsers,
        Double avgUsersPerTenant
) {
}
