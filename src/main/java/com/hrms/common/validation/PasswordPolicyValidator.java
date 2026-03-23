package com.hrms.common.validation;

import com.hrms.common.exception.ApiException;
import org.springframework.http.HttpStatus;

public final class PasswordPolicyValidator {

    private PasswordPolicyValidator() {
    }

    public static void validateStrongPassword(String password) {
        if (password == null || password.length() < 8) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Password must be at least 8 characters long");
        }

        boolean hasUpper = password.chars().anyMatch(Character::isUpperCase);
        boolean hasLower = password.chars().anyMatch(Character::isLowerCase);
        boolean hasDigit = password.chars().anyMatch(Character::isDigit);
        boolean hasSpecial = password.chars().anyMatch(ch -> !Character.isLetterOrDigit(ch));

        if (!(hasUpper && hasLower && hasDigit && hasSpecial)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Password must contain uppercase, lowercase, number, and special character"
            );
        }
    }
}
