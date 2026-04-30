package com.hrms.master.service;

import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.common.validation.PasswordPolicyValidator;
import com.hrms.master.dto.CreateTenantRequest;
import com.hrms.master.dto.TenantResponse;
import com.hrms.master.entity.TenantEntity;
import com.hrms.master.entity.TenantSequenceEntity;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.TenantRepository;
import com.hrms.master.repository.TenantSequenceRepository;
import com.hrms.master.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class TenantOnboardingService {

    private final JdbcTemplate jdbcTemplate;
    private final TenantRepository tenantRepository;
    private final TenantSequenceRepository tenantSequenceRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TenantFlywayMigrationService tenantFlywayMigrationService;
    private final TenantSequenceService tenantSequenceService;
    private final TenantLogoStorageService tenantLogoStorageService;

    @Transactional(transactionManager = "masterTransactionManager", rollbackFor = Exception.class)
    public TenantResponse onboardTenant(CreateTenantRequest request) {
        return onboardTenant(request, null);
    }

    @Transactional(transactionManager = "masterTransactionManager", rollbackFor = Exception.class)
    public TenantResponse onboardTenant(CreateTenantRequest request, MultipartFile logo) {
        UUID tenantId = UUID.randomUUID();
        String tenantCode = normalizeTenantCode(request.tenantCode());
        String databaseName = "tenant_" + tenantId;
        String safeDatabaseName = validateDatabaseName(databaseName);
        boolean databaseCreated = false;
        String storedLogoUrl = null;

        if (tenantRepository.existsByTenantCode(tenantCode)) {
            throw new ApiException(HttpStatus.CONFLICT, "tenantCode already exists");
        }

        PasswordPolicyValidator.validateStrongPassword(request.adminPassword());
        tenantLogoStorageService.validateLogo(logo);

        try {
            // Step 1: create tenant database
            createTenantDatabase(safeDatabaseName);
            databaseCreated = true;

            // Step 2: migrate tenant schema
            tenantFlywayMigrationService.migrateTenantDatabase(safeDatabaseName);

            // Step 3: persist tenant in master DB
            TenantEntity tenant = tenantRepository.save(TenantEntity.builder()
                    .id(tenantId)
                    .name(request.name())
                    .tenantCode(tenantCode)
                    .databaseName(safeDatabaseName)
                    .build());

            if (logo != null && !logo.isEmpty()) {
                storedLogoUrl = tenantLogoStorageService.storeLogo(tenantId, logo);
                tenant.setTenantLogoUrl(storedLogoUrl);
                tenant = tenantRepository.save(tenant);
            }

            // Step 4: initialize tenant sequence row
            tenantSequenceRepository.save(TenantSequenceEntity.builder()
                    .tenantId(tenantId)
                    .lastSequence(0L)
                    .build());

            // Step 5: create tenant ADMIN user in master DB with generated business user ID
            long adminSequence = tenantSequenceService.nextUserSequence(tenantId);
            String adminUserId = buildUserId(tenantCode, adminSequence);

            UserEntity adminUser = userRepository.save(UserEntity.builder()
                    .id(adminUserId)
                    .email(request.adminEmail())
                    .fullName(request.adminEmail())
                    .password(passwordEncoder.encode(request.adminPassword()))
                    .tenantId(tenantId)
                    .role(Role.ADMIN)
                    .designation(request.adminDesignation())
                    .joiningDate(LocalDate.now())
                    .isFirstLogin(true)
                    .mustChangePassword(true)
                    .build());

            return toResponse(tenant, adminUser);
        } catch (Exception exception) {
            tenantLogoStorageService.deleteLogoQuietly(storedLogoUrl);
            if (databaseCreated) {
                dropDatabaseQuietly(safeDatabaseName);
            }
            throw exception;
        }
    }

    private void createTenantDatabase(String databaseName) {
        String createDatabaseSql = "CREATE DATABASE `" + databaseName + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci";
        jdbcTemplate.execute(createDatabaseSql);
        log.info("Tenant database created: {}", databaseName);
    }

    private String validateDatabaseName(String databaseName) {
        if (!databaseName.matches("^[a-zA-Z0-9_-]+$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Generated database name contains invalid characters");
        }
        return databaseName;
    }

    private String normalizeTenantCode(String tenantCode) {
        if (tenantCode == null || tenantCode.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "tenantCode is required");
        }

        String normalized = tenantCode.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() > 32) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "tenantCode must be at most 32 characters");
        }
        if (!normalized.matches("^[A-Z0-9]+$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "tenantCode must be uppercase alphanumeric");
        }

        return normalized;
    }

    private String buildUserId(String tenantCode, long sequence) {
        return tenantCode + "-" + String.format("%04d", sequence);
    }

    private TenantResponse toResponse(TenantEntity tenant, UserEntity adminUser) {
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
                .adminUserId(adminUser.getId())
                .adminEmail(adminUser.getEmail())
                .build();
    }

    private void dropDatabaseQuietly(String databaseName) {
        try {
            jdbcTemplate.execute("DROP DATABASE IF EXISTS `" + databaseName + "`");
            log.warn("Tenant onboarding failed. Database rolled back: {}", databaseName);
        } catch (Exception dropException) {
            log.error("Failed to rollback tenant database: {}", databaseName, dropException);
        }
    }
}
