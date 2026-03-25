package com.hrms.auth.service;

import com.hrms.auth.dto.AuthResponse;
import com.hrms.auth.dto.LoginRequest;
import com.hrms.auth.dto.ResetPasswordRequest;
import com.hrms.auth.dto.ResetPasswordResponse;
import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.JwtService;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.common.validation.PasswordPolicyValidator;
import com.hrms.master.entity.TenantEntity;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.TenantRepository;
import com.hrms.master.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final Map<UUID, String> tenantDatabaseCache = new ConcurrentHashMap<>();

    @Transactional(readOnly = true, transactionManager = "masterTransactionManager")
    public AuthResponse login(LoginRequest request) {
        UserEntity user = resolveUserForLogin(request);

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }

        String databaseName = resolveDatabaseName(user);

        AuthenticatedUser authenticatedUser = AuthenticatedUser.builder()
                .userId(user.getId())
                .email(user.getEmail())
                .role(user.getRole())
                .tenantId(user.getTenantId())
                .databaseName(databaseName)
                .isFirstLogin(user.isFirstLogin())
                .build();

        String token = jwtService.generateToken(authenticatedUser);

        return AuthResponse.builder()
                .token(token)
                .userId(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .role(user.getRole())
                .tenantId(user.getTenantId())
                .databaseName(databaseName)
                .isFirstLogin(user.isFirstLogin())
                .mustChangePassword(user.isMustChangePassword())
                .build();
    }

    @Transactional(transactionManager = "masterTransactionManager")
    public ResetPasswordResponse resetPassword(ResetPasswordRequest request) {
        AuthenticatedUser actor = SecurityUtils.currentUser();

        UserEntity user = userRepository.findActiveById(actor.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        PasswordPolicyValidator.validateStrongPassword(request.newPassword());
        if (passwordEncoder.matches(request.newPassword(), user.getPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "New password must be different from current password");
        }

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);
        user.setFirstLogin(false);
        userRepository.save(user);

        return new ResetPasswordResponse("Password reset successfully");
    }

    private UserEntity resolveUserForLogin(LoginRequest request) {
        String tenantCode = normalizeTenantCode(request.tenantCode());

        if (tenantCode != null) {
            TenantEntity tenant = tenantRepository.findByTenantCode(tenantCode)
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Invalid tenantCode"));

            return userRepository.findByEmailAndTenantId(request.email(), tenant.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));
        }

        // SUPER_ADMIN is the only principal allowed to authenticate without tenantCode.
        return userRepository.findByEmailAndTenantIdIsNull(request.email())
                .filter(user -> user.getRole() == Role.SUPER_ADMIN)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.UNAUTHORIZED,
                        "tenantCode is required for tenant user login"
                ));
    }

    private String resolveDatabaseName(UserEntity user) {
        if (user.getTenantId() == null) {
            return null;
        }

        return tenantDatabaseCache.computeIfAbsent(user.getTenantId(), this::resolveDatabaseNameByTenantId);
    }

    private String resolveDatabaseNameByTenantId(UUID tenantId) {
        TenantEntity tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Tenant not found for user"));
        return tenant.getDatabaseName();
    }

    private String normalizeTenantCode(String tenantCode) {
        if (tenantCode == null || tenantCode.isBlank()) {
            return null;
        }
        String normalized = tenantCode.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() > 32 || !normalized.matches("^[A-Z0-9]+$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid tenantCode");
        }
        return normalized;
    }
}
