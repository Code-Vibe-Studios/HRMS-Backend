package com.hrms.modules.superadmin.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.Role;
import com.hrms.common.enums.TenantStatus;
import com.hrms.common.enums.UserStatus;
import com.hrms.common.exception.ApiException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.TenantRepository;
import com.hrms.master.repository.UserRepository;
import com.hrms.master.service.TenantLogoStorageService;
import com.hrms.modules.user.service.PasswordGenerator;
import com.hrms.modules.superadmin.dto.SuperAdminStatsResponse;
import com.hrms.modules.superadmin.dto.TenantAnalyticsResponse;
import com.hrms.modules.superadmin.dto.TenantUserPasswordResetResponse;
import com.hrms.modules.superadmin.dto.TenantUserResponse;
import com.hrms.modules.superadmin.dto.TenantUsersPageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SuperAdminAnalyticsService {

    private final TenantRepository tenantRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordGenerator passwordGenerator;
    private final TenantLogoStorageService tenantLogoStorageService;

    @Transactional(readOnly = true, transactionManager = "masterTransactionManager")
    public List<TenantAnalyticsResponse> getTenantAnalytics() {
        ensureSuperAdmin(SecurityUtils.currentUser());

        return tenantRepository.fetchTenantAnalytics()
                .stream()
                .map(this::toTenantAnalyticsResponse)
                .toList();
    }

    @Transactional(readOnly = true, transactionManager = "masterTransactionManager")
    public SuperAdminStatsResponse getStats() {
        ensureSuperAdmin(SecurityUtils.currentUser());

        long totalTenants = tenantRepository.count();
        long totalUsers = userRepository.countByTenantIdIsNotNull();
        double avgUsersPerTenant = totalTenants == 0 ? 0d : ((double) totalUsers) / totalTenants;

        return SuperAdminStatsResponse.builder()
                .totalTenants(totalTenants)
                .totalUsers(totalUsers)
                .avgUsersPerTenant(avgUsersPerTenant)
                .build();
    }

    @Transactional(readOnly = true, transactionManager = "masterTransactionManager")
    public TenantUsersPageResponse getTenantUsers(
            UUID tenantId,
            int page,
            int size,
            String search,
            Role role,
            UserStatus status
    ) {
        ensureSuperAdmin(SecurityUtils.currentUser());

        if (page < 0 || size <= 0 || size > 200) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid pagination parameters");
        }
        if (role == Role.SUPER_ADMIN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "role must be ADMIN, HR, or EMPLOYEE");
        }

        if (!tenantRepository.existsById(tenantId)) {
            throw new ResourceNotFoundException("Tenant not found");
        }

        Pageable pageable = PageRequest.of(page, size);
        Page<TenantUserResponse> users = userRepository.findTenantUsers(
                tenantId,
                normalizeSearch(search),
                role,
                resolveDeletedFilter(status),
                pageable
        ).map(this::toUserResponse);

        return TenantUsersPageResponse.builder()
                .content(users.getContent())
                .totalElements(users.getTotalElements())
                .totalPages(users.getTotalPages())
                .currentPage(users.getNumber())
                .size(users.getSize())
                .build();
    }

    @Transactional(readOnly = true, transactionManager = "masterTransactionManager")
    public TenantUserResponse getTenantUser(UUID tenantId, String userId) {
        ensureSuperAdmin(SecurityUtils.currentUser());
        return toUserResponse(loadTenantUser(tenantId, userId));
    }

    @Transactional(transactionManager = "masterTransactionManager")
    public TenantUserResponse updateTenantUserStatus(UUID tenantId, String userId, UserStatus status) {
        ensureSuperAdmin(SecurityUtils.currentUser());
        UserEntity user = loadTenantUser(tenantId, userId);

        user.setDeleted(status == UserStatus.INACTIVE);
        return toUserResponse(userRepository.save(user));
    }

    @Transactional(transactionManager = "masterTransactionManager")
    public TenantUserPasswordResetResponse resetTenantUserPassword(UUID tenantId, String userId) {
        ensureSuperAdmin(SecurityUtils.currentUser());

        UserEntity user = loadTenantUser(tenantId, userId);
        String temporaryPassword = passwordGenerator.generatePassword();

        user.setPassword(passwordEncoder.encode(temporaryPassword));
        user.setMustChangePassword(true);
        user.setFirstLogin(true);
        UserEntity saved = userRepository.save(user);

        return TenantUserPasswordResetResponse.builder()
                .message("Temporary password generated successfully")
                .temporaryPassword(temporaryPassword)
                .user(toUserResponse(saved))
                .build();
    }

    private UserEntity loadTenantUser(UUID tenantId, String userId) {
        if (!tenantRepository.existsById(tenantId)) {
            throw new ResourceNotFoundException("Tenant not found");
        }

        return userRepository.findAnyByIdAndTenantId(userId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found in tenant"));
    }

    private void ensureSuperAdmin(AuthenticatedUser actor) {
        if (actor.role() != Role.SUPER_ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only SUPER_ADMIN can access this API");
        }
    }

    private long nvl(Long value) {
        return value == null ? 0 : value;
    }

    private TenantAnalyticsResponse toTenantAnalyticsResponse(TenantRepository.TenantAnalyticsProjection projection) {
        String tenantLogoUrl = tenantLogoStorageService.toPublicLogoUrl(projection.getTenantLogoUrl());
        return TenantAnalyticsResponse.builder()
                .tenantId(UUID.fromString(projection.getTenantId()))
                .tenantName(projection.getTenantName())
                .tenantCode(projection.getTenantCode())
                .status(TenantStatus.valueOf(projection.getTenantStatus()))
                .tenantLogoUrl(tenantLogoUrl)
                .logoUrl(tenantLogoUrl)
                .companyLogoUrl(tenantLogoUrl)
                .totalUsers(nvl(projection.getTotalUsers()))
                .adminCount(nvl(projection.getAdminCount()))
                .hrCount(nvl(projection.getHrCount()))
                .employeeCount(nvl(projection.getEmployeeCount()))
                .build();
    }

    private TenantUserResponse toUserResponse(UserEntity user) {
        UserStatus status = user.isDeleted() ? UserStatus.INACTIVE : UserStatus.ACTIVE;
        return TenantUserResponse.builder()
                .id(user.getId())
                .name(user.getFullName())
                .email(user.getEmail())
                .role(user.getRole())
                .status(status)
                .employeeId(user.getId())
                .fullName(user.getFullName())
                .tenantId(user.getTenantId())
                .designation(user.getDesignation())
                .joiningDate(user.getJoiningDate())
                .isFirstLogin(user.isFirstLogin())
                .createdAt(user.getCreatedAt())
                .build();
    }

    private String normalizeSearch(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }
        return "%" + search.trim().toLowerCase() + "%";
    }

    private Boolean resolveDeletedFilter(UserStatus status) {
        if (status == null) {
            return null;
        }
        if (status == UserStatus.ACTIVE) {
            return false;
        }
        return true;
    }
}
