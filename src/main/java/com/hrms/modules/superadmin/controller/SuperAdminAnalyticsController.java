package com.hrms.modules.superadmin.controller;

import com.hrms.modules.superadmin.dto.SuperAdminStatsResponse;
import com.hrms.modules.superadmin.dto.TenantAnalyticsResponse;
import com.hrms.modules.superadmin.dto.TenantUserResponse;
import com.hrms.modules.superadmin.service.SuperAdminAnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/super-admin")
@RequiredArgsConstructor
public class SuperAdminAnalyticsController {

    private final SuperAdminAnalyticsService superAdminAnalyticsService;

    @GetMapping("/tenants")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<List<TenantAnalyticsResponse>> getTenantAnalytics() {
        return ResponseEntity.ok(superAdminAnalyticsService.getTenantAnalytics());
    }

    @GetMapping("/stats")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<SuperAdminStatsResponse> getStats() {
        return ResponseEntity.ok(superAdminAnalyticsService.getStats());
    }

    @GetMapping("/tenants/{tenantId}/users")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<Page<TenantUserResponse>> getTenantUsers(
            @PathVariable UUID tenantId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(superAdminAnalyticsService.getTenantUsers(tenantId, page, size));
    }
}
