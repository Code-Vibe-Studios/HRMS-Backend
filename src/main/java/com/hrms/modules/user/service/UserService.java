package com.hrms.modules.user.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.master.entity.TenantEntity;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.TenantRepository;
import com.hrms.master.repository.UserRepository;
import com.hrms.modules.user.dto.CreateUserRequest;
import com.hrms.modules.user.dto.HrUserOptionResponse;
import com.hrms.modules.user.dto.UserSearchResponse;
import com.hrms.modules.user.dto.UserActionResponse;
import com.hrms.modules.user.dto.UserResponse;
import com.hrms.modules.user.dto.UserUpdateRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private static final Set<Role> ADMIN_CREATABLE_ROLES = Set.of(Role.HR, Role.EMPLOYEE);
    private static final Set<Role> HR_CREATABLE_ROLES = Set.of(Role.EMPLOYEE);

    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserProvisioningService userProvisioningService;

    @Transactional(transactionManager = "masterTransactionManager")
    public UserResponse createUser(CreateUserRequest request) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        UUID tenantId = requireTenantContext(actor);

        TenantEntity tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Tenant not found"));

        ProvisionedUser provisionedUser = userProvisioningService.createUser(new UserProvisioningRequest(
                tenantId,
                tenant.getTenantCode(),
                tenant.getDatabaseName(),
                actor.role(),
                request.email(),
                request.fullName(),
                request.password(),
                request.role(),
                request.joiningDate(),
                request.designation()
        ), false);

        return toResponse(provisionedUser.user());
    }

    @Transactional(readOnly = true, transactionManager = "masterTransactionManager")
    public List<UserResponse> getUsers() {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        UUID tenantId = requireTenantContext(actor);

        return userRepository.findAllByTenantId(tenantId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true, transactionManager = "masterTransactionManager")
    public List<HrUserOptionResponse> getHrUsers() {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        UUID tenantId = requireTenantContext(actor);

        return userRepository.findAllByTenantIdAndRoleOrderByEmailAsc(tenantId, Role.HR)
                .stream()
                .map(user -> HrUserOptionResponse.builder()
                        .id(user.getId())
                        .name(user.getFullName())
                        .email(user.getEmail())
                        .build())
                .toList();
    }

    @Transactional(readOnly = true, transactionManager = "masterTransactionManager")
    public List<UserSearchResponse> searchUsers(String query) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        UUID tenantId = requireTenantContext(actor);
        String normalizedQuery = normalizeSearchQuery(query);

        List<UserEntity> users = actor.role() == Role.ADMIN
                ? userRepository.searchUsersForAdmin(tenantId, normalizedQuery, 10)
                : userRepository.searchUsersForHr(tenantId, normalizedQuery, 10);

        return users.stream()
                .map(user -> new UserSearchResponse(user.getId(), user.getFullName(), user.getEmail()))
                .toList();
    }

    @Transactional(transactionManager = "masterTransactionManager")
    public UserActionResponse expirePassword(String userId) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        UUID tenantId = requireTenantContext(actor);

        if (actor.role() != Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only ADMIN can expire password");
        }

        UserEntity target = userRepository.findByIdAndTenantId(userId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        target.setPassword(passwordEncoder.encode("password"));
        target.setMustChangePassword(true);
        userRepository.save(target);

        return new UserActionResponse("Password expired successfully");
    }

    @Transactional(transactionManager = "masterTransactionManager")
    public UserResponse updateUser(String userId, UserUpdateRequest request) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        UUID tenantId = requireTenantContext(actor);

        if (actor.role() != Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only ADMIN can update users");
        }

        UserEntity target = userRepository.findByIdAndTenantId(userId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (request.role() != null) {
            validateRoleAssignment(actor.role(), request.role());
            target.setRole(request.role());
        }

        if (request.fullName() != null) {
            target.setFullName(normalizeFullName(request.fullName()));
        }

        if (request.designation() != null && !request.designation().isBlank()) {
            target.setDesignation(request.designation());
        }

        UserEntity saved = userRepository.save(target);
        return toResponse(saved);
    }

    @Transactional(transactionManager = "masterTransactionManager")
    public UserActionResponse deleteUser(String userId) {
        UserEntity target = validateDelete(userId);
        target.setDeleted(true);
        userRepository.save(target);

        return new UserActionResponse("User deleted successfully");
    }

    private UUID requireTenantContext(AuthenticatedUser actor) {
        if (actor.tenantId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Operation is only allowed for tenant users");
        }
        return actor.tenantId();
    }

    private void validateRoleAssignment(Role actorRole, Role targetRole) {
        if (actorRole == Role.ADMIN && ADMIN_CREATABLE_ROLES.contains(targetRole)) {
            return;
        }

        if (actorRole == Role.HR && HR_CREATABLE_ROLES.contains(targetRole)) {
            return;
        }

        throw new ApiException(HttpStatus.FORBIDDEN, "Insufficient permission for this role assignment");
    }

    private UserEntity validateDelete(String userId) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        UUID tenantId = requireTenantContext(actor);

        if (actor.role() != Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only ADMIN can delete users");
        }

        UserEntity target = userRepository.findByIdAndTenantId(userId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (target.getRole() == Role.SUPER_ADMIN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SUPER_ADMIN cannot be deleted");
        }

        if (actor.userId().equals(target.getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Currently logged-in user cannot be deleted");
        }

        if (target.getRole() == Role.ADMIN && userRepository.countByTenantIdAndRole(tenantId, Role.ADMIN) <= 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Last ADMIN in tenant cannot be deleted");
        }

        return target;
    }

    private UserResponse toResponse(UserEntity entity) {
        return UserResponse.builder()
                .id(entity.getId())
                .email(entity.getEmail())
                .fullName(entity.getFullName())
                .tenantId(entity.getTenantId())
                .role(entity.getRole())
                .designation(entity.getDesignation())
                .joiningDate(entity.getJoiningDate())
                .isFirstLogin(entity.isFirstLogin())
                .createdAt(entity.getCreatedAt())
                .build();
    }

    private String normalizeSearchQuery(String query) {
        if (query == null || query.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "q is required");
        }
        return "%" + query.trim() + "%";
    }

    private String normalizeFullName(String fullName) {
        if (fullName == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "fullName is required");
        }

        String normalized = fullName.trim();
        if (normalized.length() < 2) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "fullName must be at least 2 characters");
        }
        return normalized;
    }
}
