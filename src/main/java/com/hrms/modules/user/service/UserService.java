package com.hrms.modules.user.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.common.validation.PasswordPolicyValidator;
import com.hrms.master.entity.TenantEntity;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.TenantRepository;
import com.hrms.master.repository.UserRepository;
import com.hrms.master.service.TenantSequenceService;
import com.hrms.modules.leave.service.LeaveBalanceProvisioningService;
import com.hrms.modules.user.dto.CreateUserRequest;
import com.hrms.modules.user.dto.HrUserOptionResponse;
import com.hrms.modules.user.dto.UserSearchResponse;
import com.hrms.modules.user.dto.UserActionResponse;
import com.hrms.modules.user.dto.UserResponse;
import com.hrms.modules.user.dto.UserUpdateRequest;
import com.hrms.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDate;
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
    private final TenantSequenceService tenantSequenceService;
    private final PasswordEncoder passwordEncoder;
    private final LeaveBalanceProvisioningService leaveBalanceProvisioningService;

    @Transactional(transactionManager = "masterTransactionManager")
    public UserResponse createUser(CreateUserRequest request) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        // Critical tenant-safety rule: tenant is always derived from authenticated context.
        UUID tenantId = requireTenantContext(actor);

        validateRoleAssignment(actor.role(), request.role());
        PasswordPolicyValidator.validateStrongPassword(request.password());
        LocalDate joiningDate = request.joiningDate() != null ? request.joiningDate() : LocalDate.now();
        if (joiningDate.isAfter(LocalDate.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "joiningDate cannot be in the future");
        }

        if (userRepository.existsByEmailAndTenantId(request.email(), tenantId)) {
            throw new ApiException(HttpStatus.CONFLICT, "Email already exists in this tenant");
        }

        TenantEntity tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Tenant not found"));

        long nextSequence = tenantSequenceService.nextUserSequence(tenantId);
        String generatedUserId = tenant.getTenantCode() + "-" + String.format("%04d", nextSequence);

        UserEntity newUser = userRepository.save(UserEntity.builder()
                .id(generatedUserId)
                .email(request.email())
                .fullName(normalizeFullName(request.fullName()))
                .password(passwordEncoder.encode(request.password()))
                .tenantId(tenantId)
                .role(request.role())
                .designation(request.designation())
                .joiningDate(joiningDate)
                .isFirstLogin(true)
                .build());

        initializeLeaveBalances(newUser, tenant.getDatabaseName(), tenantId);

        return toResponse(newUser);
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
                : userRepository.searchUsersForHr(tenantId, actor.userId(), normalizedQuery, 10);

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

    private void initializeLeaveBalances(UserEntity user, String tenantDatabaseName, UUID tenantId) {
        Runnable initializationTask = () -> createLeaveBalancesForUser(
                tenantDatabaseName,
                tenantId,
                user.getId(),
                user.getJoiningDate()
        );

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    initializationTask.run();
                }
            });
            return;
        }

        initializationTask.run();
    }

    private void createLeaveBalancesForUser(
            String tenantDatabaseName,
            UUID tenantId,
            String userId,
            LocalDate joiningDate
    ) {
        if (tenantDatabaseName == null || tenantDatabaseName.isBlank()) {
            log.warn("Skipping leave balance provisioning for user {} because tenant database is missing", userId);
            return;
        }

        String previousTenant = TenantContext.getCurrentTenant();
        try {
            TenantContext.setCurrentTenant(tenantDatabaseName);
            leaveBalanceProvisioningService.provisionBalancesForUser(
                    tenantId,
                    userId,
                    joiningDate != null ? joiningDate : LocalDate.now()
            );
        } catch (Exception exception) {
            log.error("Failed to provision leave balances for new user {}", userId, exception);
        } finally {
            restoreTenantContext(previousTenant);
        }
    }

    private void restoreTenantContext(String previousTenant) {
        if (previousTenant != null && !previousTenant.isBlank()) {
            TenantContext.setCurrentTenant(previousTenant);
            return;
        }

        TenantContext.clear();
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

    private String normalizeSearchQuery(String query) {
        if (query == null || query.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "q is required");
        }
        return "%" + query.trim() + "%";
    }
}
