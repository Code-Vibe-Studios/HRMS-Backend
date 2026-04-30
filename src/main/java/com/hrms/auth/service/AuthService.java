package com.hrms.auth.service;

import com.hrms.auth.dto.AuthResponse;
import com.hrms.auth.dto.ChangePasswordRequest;
import com.hrms.auth.dto.LoginRequest;
import com.hrms.auth.dto.ResetPasswordRequest;
import com.hrms.auth.dto.ResetPasswordResponse;
import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.JwtService;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.master.entity.TenantEntity;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.TenantRepository;
import com.hrms.master.repository.UserRepository;
import com.hrms.master.service.TenantLogoStorageService;
import com.hrms.tenant.TenantStatusGuard;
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
    private final PasswordChangeService passwordChangeService;
    private final TenantStatusGuard tenantStatusGuard;
    private final TenantLogoStorageService tenantLogoStorageService;
    private final Map<UUID, String> tenantDatabaseCache = new ConcurrentHashMap<>();

    @Transactional(readOnly = true, transactionManager = "masterTransactionManager")
    public AuthResponse login(LoginRequest request) {
        UserEntity user = resolveUserForLogin(request);

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }

        TenantEntity tenant = resolveTenantForAuthenticatedUser(user);
        String databaseName = tenant != null ? tenant.getDatabaseName() : null;

        AuthenticatedUser authenticatedUser = AuthenticatedUser.builder()
                .userId(user.getId())
                .email(user.getEmail())
                .role(user.getRole())
                .tenantId(user.getTenantId())
                .databaseName(databaseName)
                .isFirstLogin(user.isFirstLogin())
                .build();

        String token = jwtService.generateToken(authenticatedUser);

        String tenantLogoUrl = tenant != null ? tenantLogoStorageService.toPublicLogoUrl(tenant.getTenantLogoUrl()) : null;

        return new AuthResponse(
                token,
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                user.getTenantId(),
                tenant != null ? tenant.getTenantCode() : null,
                databaseName,
                tenantLogoUrl,
                tenantLogoUrl,
                tenantLogoUrl,
                user.isFirstLogin(),
                user.isMustChangePassword()
        );
    }

    @Transactional(transactionManager = "masterTransactionManager")
    public ResetPasswordResponse resetPassword(ResetPasswordRequest request) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        passwordChangeService.resetPasswordWithoutOldPassword(actor.userId(), request.newPassword());
        return new ResetPasswordResponse("Password reset successfully");
    }

    @Transactional(transactionManager = "masterTransactionManager")
    public ResetPasswordResponse changePassword(ChangePasswordRequest request) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        passwordChangeService.changePassword(actor.userId(), request.oldPassword(), request.newPassword());
        return new ResetPasswordResponse("Password changed successfully");
    }

    private UserEntity resolveUserForLogin(LoginRequest request) {
        String tenantCode = normalizeTenantCode(request.tenantCode());
        String normalizedEmail = normalizeEmail(request.email());

        if (tenantCode != null) {
            TenantEntity tenant = tenantRepository.findByTenantCode(tenantCode)
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Invalid tenantCode"));
            tenantStatusGuard.requireActiveTenant(tenant);

            return userRepository.findByEmailAndTenantId(normalizedEmail, tenant.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));
        }

        // SUPER_ADMIN is the only principal allowed to authenticate without tenantCode.
        return userRepository.findByEmailAndTenantIdIsNull(normalizedEmail)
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
        TenantEntity tenant = tenantStatusGuard.requireActiveTenant(tenantId);
        return tenant.getDatabaseName();
    }

    private TenantEntity resolveTenantForAuthenticatedUser(UserEntity user) {
        if (user.getTenantId() == null) {
            return null;
        }
        return tenantStatusGuard.requireActiveTenant(user.getTenantId());
    }

    public void evictTenantDatabaseCache(UUID tenantId) {
        tenantDatabaseCache.remove(tenantId);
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

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "email is required");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
