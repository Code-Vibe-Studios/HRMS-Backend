package com.hrms.modules.profile.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.auth.service.PasswordChangeService;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.UserRepository;
import com.hrms.modules.profile.dto.ChangePasswordRequest;
import com.hrms.modules.profile.dto.PasswordChangeResponse;
import com.hrms.modules.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProfileService {

    private final UserRepository userRepository;
    private final PasswordChangeService passwordChangeService;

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
        passwordChangeService.changePassword(actor.userId(), request.oldPassword(), request.newPassword());
        return new PasswordChangeResponse("Password updated successfully");
    }
}
