package com.hrms.modules.superadmin.controller;

import com.hrms.common.enums.Role;
import com.hrms.common.enums.UserStatus;
import com.hrms.master.dto.TenantResponse;
import com.hrms.modules.superadmin.dto.SuperAdminStatsResponse;
import com.hrms.modules.superadmin.dto.TenantAnalyticsResponse;
import com.hrms.modules.superadmin.dto.TenantUsersPageResponse;
import com.hrms.modules.superadmin.service.SuperAdminAnalyticsService;
import com.hrms.modules.superadmin.service.TenantLifecycleService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping({"/super-admin", "/api/super-admin"})
@RequiredArgsConstructor
public class SuperAdminAnalyticsController {

    private final SuperAdminAnalyticsService superAdminAnalyticsService;
    private final TenantLifecycleService tenantLifecycleService;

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
    public ResponseEntity<TenantUsersPageResponse> getTenantUsers(
            @PathVariable UUID tenantId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) UserStatus status
    ) {
        return ResponseEntity.ok(superAdminAnalyticsService.getTenantUsers(
                tenantId,
                page,
                size,
                search,
                role,
                status
        ));
    }

    @PatchMapping("/tenants/{tenantId}/deactivate")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<TenantResponse> deactivateTenant(@PathVariable UUID tenantId) {
        return ResponseEntity.ok(tenantLifecycleService.deactivateTenant(tenantId));
    }

    @PatchMapping("/tenants/{tenantId}/activate")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<TenantResponse> activateTenant(@PathVariable UUID tenantId) {
        return ResponseEntity.ok(tenantLifecycleService.activateTenant(tenantId));
    }

    @DeleteMapping("/tenants/{tenantId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<TenantResponse> softDeleteTenant(@PathVariable UUID tenantId) {
        return ResponseEntity.ok(tenantLifecycleService.softDeleteTenant(tenantId));
    }
}
