package com.hrms.modules.superadmin.controller;

import com.hrms.common.enums.Role;
import com.hrms.common.enums.UserStatus;
import com.hrms.master.dto.TenantResponse;
import com.hrms.modules.superadmin.dto.SuperAdminStatsResponse;
import com.hrms.modules.superadmin.dto.TenantAnalyticsResponse;
import com.hrms.modules.superadmin.dto.TenantUserPasswordResetResponse;
import com.hrms.modules.superadmin.dto.TenantUserResponse;
import com.hrms.modules.superadmin.dto.TenantUserStatusUpdateRequest;
import com.hrms.modules.superadmin.dto.TenantUsersPageResponse;
import com.hrms.modules.superadmin.service.SuperAdminAnalyticsService;
import com.hrms.modules.superadmin.service.TenantLifecycleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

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

    @GetMapping("/tenants/{tenantId}/users/{userId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<TenantUserResponse> getTenantUser(
            @PathVariable UUID tenantId,
            @PathVariable String userId
    ) {
        return ResponseEntity.ok(superAdminAnalyticsService.getTenantUser(tenantId, userId));
    }

    @PatchMapping("/tenants/{tenantId}/users/{userId}/status")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<TenantUserResponse> updateTenantUserStatus(
            @PathVariable UUID tenantId,
            @PathVariable String userId,
            @Valid @RequestBody TenantUserStatusUpdateRequest request
    ) {
        return ResponseEntity.ok(superAdminAnalyticsService.updateTenantUserStatus(
                tenantId,
                userId,
                request.status()
        ));
    }

    @PatchMapping("/tenants/{tenantId}/users/{userId}/reset-password")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<TenantUserPasswordResetResponse> resetTenantUserPassword(
            @PathVariable UUID tenantId,
            @PathVariable String userId
    ) {
        return ResponseEntity.ok(superAdminAnalyticsService.resetTenantUserPassword(tenantId, userId));
    }

    @PatchMapping(value = "/tenants/{tenantId}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<TenantResponse> updateTenantLogo(
            @PathVariable UUID tenantId,
            @RequestPart("logo") MultipartFile logo
    ) {
        return ResponseEntity.ok(tenantLifecycleService.updateTenantLogo(tenantId, logo));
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
