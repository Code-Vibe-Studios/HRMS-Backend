package com.hrms.modules.user.service;

import com.hrms.common.email.EmailService;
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
import com.hrms.tenant.TenantContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;

@Slf4j
@Service
public class UserProvisioningService {

    private static final Set<Role> ADMIN_CREATABLE_ROLES = Set.of(Role.HR, Role.EMPLOYEE);
    private static final Set<Role> HR_CREATABLE_ROLES = Set.of(Role.EMPLOYEE);

    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final TenantSequenceService tenantSequenceService;
    private final PasswordEncoder passwordEncoder;
    private final LeaveBalanceProvisioningService leaveBalanceProvisioningService;
    private final PasswordGenerator passwordGenerator;
    private final EmailService emailService;
    private final TaskExecutor postCommitTaskExecutor;

    public UserProvisioningService(
            UserRepository userRepository,
            TenantRepository tenantRepository,
            TenantSequenceService tenantSequenceService,
            PasswordEncoder passwordEncoder,
            LeaveBalanceProvisioningService leaveBalanceProvisioningService,
            PasswordGenerator passwordGenerator,
            EmailService emailService,
            @Qualifier("mailTaskExecutor") TaskExecutor postCommitTaskExecutor
    ) {
        this.userRepository = userRepository;
        this.tenantRepository = tenantRepository;
        this.tenantSequenceService = tenantSequenceService;
        this.passwordEncoder = passwordEncoder;
        this.leaveBalanceProvisioningService = leaveBalanceProvisioningService;
        this.passwordGenerator = passwordGenerator;
        this.emailService = emailService;
        this.postCommitTaskExecutor = postCommitTaskExecutor;
    }

    public ProvisionedUser createUser(UserProvisioningRequest request, boolean isBulk) {
        validateRequest(request, isBulk);

        TenantEntity tenant = tenantRepository.findById(request.tenantId())
                .orElseThrow(() -> new ResourceNotFoundException("Tenant not found"));

        String normalizedEmail = normalizeEmail(request.email());
        if (userRepository.existsByEmailAndTenantId(normalizedEmail, request.tenantId())) {
            throw new ApiException(HttpStatus.CONFLICT, "Email already exists in this tenant");
        }

        String rawPassword = resolvePassword(request.password(), isBulk);
        long nextSequence = tenantSequenceService.nextUserSequence(request.tenantId());
        String userId = tenant.getTenantCode() + "-" + String.format("%04d", nextSequence);

        UserEntity user = userRepository.save(UserEntity.builder()
                .id(userId)
                .email(normalizedEmail)
                .fullName(normalizeFullName(request.fullName()))
                .password(passwordEncoder.encode(rawPassword))
                .tenantId(request.tenantId())
                .role(request.role())
                .designation(normalizeDesignation(request.designation()))
                .joiningDate(resolveJoiningDate(request.joiningDate()))
                .isFirstLogin(true)
                .mustChangePassword(true)
                .build());

        registerPostCommitActions(user, tenant.getDatabaseName(), rawPassword);
        return new ProvisionedUser(user, rawPassword);
    }

    private void validateRequest(UserProvisioningRequest request, boolean isBulk) {
        if (request.tenantId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Operation is only allowed for tenant users");
        }
        if (request.role() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "role is required");
        }
        if (request.actorRole() != null) {
            validateRoleAssignment(request.actorRole(), request.role());
        }
        if (!isBulk && request.password() != null && !request.password().isBlank()) {
            PasswordPolicyValidator.validateStrongPassword(request.password());
        }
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

    private String resolvePassword(String requestedPassword, boolean isBulk) {
        if (requestedPassword != null && !requestedPassword.isBlank()) {
            return requestedPassword;
        }
        return passwordGenerator.generatePassword();
    }

    private LocalDate resolveJoiningDate(LocalDate joiningDate) {
        LocalDate effectiveDate = joiningDate != null ? joiningDate : LocalDate.now();
        if (effectiveDate.isAfter(LocalDate.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "joiningDate cannot be in the future");
        }
        return effectiveDate;
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Email is required");
        }
        return email.trim().toLowerCase(Locale.ROOT);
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

    private String normalizeDesignation(String designation) {
        if (designation == null || designation.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Designation is required");
        }
        return designation.trim();
    }

    private void registerPostCommitActions(UserEntity user, String tenantDatabaseName, String rawPassword) {
        Runnable task = () -> {
            provisionLeaveBalances(user, tenantDatabaseName);
            emailService.sendUserCredentialsEmail(user.getEmail(), user.getEmail(), rawPassword);
        };

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    postCommitTaskExecutor.execute(task);
                }
            });
            return;
        }

        postCommitTaskExecutor.execute(task);
    }

    private void provisionLeaveBalances(UserEntity user, String tenantDatabaseName) {
        if (tenantDatabaseName == null || tenantDatabaseName.isBlank()) {
            log.warn("Skipping leave balance provisioning for user {} because tenant database is missing", user.getId());
            return;
        }

        String previousTenant = TenantContext.getCurrentTenant();
        try {
            TenantContext.setCurrentTenant(tenantDatabaseName);
            leaveBalanceProvisioningService.provisionBalancesForUser(
                    user.getTenantId(),
                    user.getId(),
                    user.getJoiningDate()
            );
        } catch (Exception exception) {
            log.error("Failed to provision leave balances for new user {}", user.getId(), exception);
        } finally {
            if (previousTenant != null && !previousTenant.isBlank()) {
                TenantContext.setCurrentTenant(previousTenant);
            } else {
                TenantContext.clear();
            }
        }
    }
}
