package com.hrms.modules.superadmin.dto;

import lombok.Builder;

import java.util.List;

@Builder
public record TenantUsersPageResponse(
        List<TenantUserResponse> content,
        long totalElements,
        int totalPages,
        int currentPage,
        int size
) {
}
