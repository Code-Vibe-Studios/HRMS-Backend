package com.hrms.modules.superadmin.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.auth.service.AuthService;
import com.hrms.common.enums.Role;
import com.hrms.common.enums.TenantStatus;
import com.hrms.common.exception.ApiException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.master.dto.TenantResponse;
import com.hrms.master.entity.TenantEntity;
import com.hrms.master.repository.TenantRepository;
import com.hrms.master.service.TenantLogoStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TenantLifecycleService {

    private final TenantRepository tenantRepository;
    private final AuthService authService;
    private final TenantLogoStorageService tenantLogoStorageService;

    @Transactional(transactionManager = "masterTransactionManager")
    public TenantResponse deactivateTenant(UUID tenantId) {
        ensureSuperAdmin(SecurityUtils.currentUser());

        TenantEntity tenant = loadTenant(tenantId);
        if (tenant.getStatus() == TenantStatus.DELETED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Deleted tenant cannot be deactivated");
        }

        tenant.setStatus(TenantStatus.INACTIVE);
        tenant.setDeactivatedAt(Instant.now());
        TenantEntity saved = tenantRepository.save(tenant);
        authService.evictTenantDatabaseCache(saved.getId());
        return toResponse(saved);
    }

    @Transactional(transactionManager = "masterTransactionManager")
    public TenantResponse activateTenant(UUID tenantId) {
        ensureSuperAdmin(SecurityUtils.currentUser());

        TenantEntity tenant = loadTenant(tenantId);
        if (tenant.getStatus() == TenantStatus.DELETED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Deleted tenant cannot be activated");
        }

        tenant.setStatus(TenantStatus.ACTIVE);
        TenantEntity saved = tenantRepository.save(tenant);
        authService.evictTenantDatabaseCache(saved.getId());
        return toResponse(saved);
    }

    @Transactional(transactionManager = "masterTransactionManager")
    public TenantResponse softDeleteTenant(UUID tenantId) {
        ensureSuperAdmin(SecurityUtils.currentUser());

        TenantEntity tenant = loadTenant(tenantId);
        tenant.setStatus(TenantStatus.DELETED);
        tenant.setDeletedAt(Instant.now());
        TenantEntity saved = tenantRepository.save(tenant);
        authService.evictTenantDatabaseCache(saved.getId());
        return toResponse(saved);
    }

    @Transactional(transactionManager = "masterTransactionManager")
    public TenantResponse updateTenantLogo(UUID tenantId, MultipartFile logo) {
        ensureSuperAdmin(SecurityUtils.currentUser());

        TenantEntity tenant = loadTenant(tenantId);
        String oldLogoUrl = tenant.getTenantLogoUrl();
        String newLogoUrl = tenantLogoStorageService.storeLogo(tenantId, logo);

        try {
            tenant.setTenantLogoUrl(newLogoUrl);
            TenantEntity saved = tenantRepository.save(tenant);
            tenantLogoStorageService.deleteLogoQuietly(oldLogoUrl);
            authService.evictTenantDatabaseCache(saved.getId());
            return toResponse(saved);
        } catch (RuntimeException exception) {
            tenantLogoStorageService.deleteLogoQuietly(newLogoUrl);
            throw exception;
        }
    }

    private TenantEntity loadTenant(UUID tenantId) {
        return tenantRepository.findById(tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Tenant not found"));
    }

    private void ensureSuperAdmin(AuthenticatedUser actor) {
        if (actor.role() != Role.SUPER_ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only SUPER_ADMIN can access this API");
        }
    }

    private TenantResponse toResponse(TenantEntity tenant) {
        String tenantLogoUrl = tenantLogoStorageService.toPublicLogoUrl(tenant.getTenantLogoUrl());
        return TenantResponse.builder()
                .id(tenant.getId())
                .name(tenant.getName())
                .tenantCode(tenant.getTenantCode())
                .databaseName(tenant.getDatabaseName())
                .status(tenant.getStatus())
                .tenantLogoUrl(tenantLogoUrl)
                .logoUrl(tenantLogoUrl)
                .companyLogoUrl(tenantLogoUrl)
                .createdAt(tenant.getCreatedAt())
                .updatedAt(tenant.getUpdatedAt())
                .deactivatedAt(tenant.getDeactivatedAt())
                .deletedAt(tenant.getDeletedAt())
                .build();
    }
}
