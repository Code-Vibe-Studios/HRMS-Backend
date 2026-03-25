package com.hrms.modules.superadmin.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.TenantRepository;
import com.hrms.master.repository.UserRepository;
import com.hrms.modules.superadmin.dto.SuperAdminStatsResponse;
import com.hrms.modules.superadmin.dto.TenantAnalyticsResponse;
import com.hrms.modules.superadmin.dto.TenantUserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SuperAdminAnalyticsService {

    private final TenantRepository tenantRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true, transactionManager = "masterTransactionManager")
    public List<TenantAnalyticsResponse> getTenantAnalytics() {
        ensureSuperAdmin(SecurityUtils.currentUser());

        return tenantRepository.fetchTenantAnalytics()
                .stream()
                .map(projection -> TenantAnalyticsResponse.builder()
                        .tenantId(UUID.fromString(projection.getTenantId()))
                        .tenantName(projection.getTenantName())
                        .tenantCode(projection.getTenantCode())
                        .totalUsers(nvl(projection.getTotalUsers()))
                        .adminCount(nvl(projection.getAdminCount()))
                        .hrCount(nvl(projection.getHrCount()))
                        .employeeCount(nvl(projection.getEmployeeCount()))
                        .build())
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
    public Page<TenantUserResponse> getTenantUsers(UUID tenantId, int page, int size) {
        ensureSuperAdmin(SecurityUtils.currentUser());

        if (page < 0 || size <= 0 || size > 200) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid pagination parameters");
        }

        if (!tenantRepository.existsById(tenantId)) {
            throw new ResourceNotFoundException("Tenant not found");
        }

        Pageable pageable = PageRequest.of(page, size);
        return userRepository.findAllByTenantId(tenantId, pageable).map(this::toUserResponse);
    }

    private void ensureSuperAdmin(AuthenticatedUser actor) {
        if (actor.role() != Role.SUPER_ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only SUPER_ADMIN can access this API");
        }
    }

    private long nvl(Long value) {
        return value == null ? 0 : value;
    }

    private TenantUserResponse toUserResponse(UserEntity user) {
        return TenantUserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .tenantId(user.getTenantId())
                .role(user.getRole())
                .designation(user.getDesignation())
                .joiningDate(user.getJoiningDate())
                .isFirstLogin(user.isFirstLogin())
                .createdAt(user.getCreatedAt())
                .build();
    }
}
