package com.hrms.auth.service;

import com.hrms.common.exception.ApiException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.common.validation.PasswordPolicyValidator;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class PasswordChangeService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional(transactionManager = "masterTransactionManager")
    public void changePassword(String userId, String oldPassword, String newPassword) {
        UserEntity user = loadUser(userId);
        validateOldPassword(user, oldPassword);
        applyNewPassword(user, newPassword);
    }

    @Transactional(transactionManager = "masterTransactionManager")
    public void resetPasswordWithoutOldPassword(String userId, String newPassword) {
        UserEntity user = loadUser(userId);
        applyNewPassword(user, newPassword);
    }

    private UserEntity loadUser(String userId) {
        return userRepository.findActiveById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private void validateOldPassword(UserEntity user, String oldPassword) {
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Old password is incorrect");
        }
    }

    private void applyNewPassword(UserEntity user, String newPassword) {
        PasswordPolicyValidator.validateStrongPassword(newPassword);

        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "New password must be different from current password");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setMustChangePassword(false);
        user.setFirstLogin(false);
        user.setPasswordUpdatedAt(Instant.now());
        userRepository.save(user);
    }
}
