package com.hrms.modules.profile.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.exception.ApiException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.common.validation.PasswordPolicyValidator;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.UserRepository;
import com.hrms.modules.profile.dto.ChangePasswordRequest;
import com.hrms.modules.profile.dto.PasswordChangeResponse;
import com.hrms.modules.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProfileService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true, transactionManager = "masterTransactionManager")
    public UserResponse getProfile() {
        AuthenticatedUser actor = SecurityUtils.currentUser();

        UserEntity user = userRepository.findActiveById(actor.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        return UserResponse.builder()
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

    @Transactional(transactionManager = "masterTransactionManager")
    public PasswordChangeResponse changePassword(ChangePasswordRequest request) {
        AuthenticatedUser actor = SecurityUtils.currentUser();

        UserEntity user = userRepository.findActiveById(actor.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (!passwordEncoder.matches(request.oldPassword(), user.getPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Old password is incorrect");
        }

        if (request.oldPassword().equals(request.newPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "New password must be different from old password");
        }

        PasswordPolicyValidator.validateStrongPassword(request.newPassword());

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);
        user.setFirstLogin(false);
        userRepository.save(user);

        return new PasswordChangeResponse("Password updated successfully");
    }
}
