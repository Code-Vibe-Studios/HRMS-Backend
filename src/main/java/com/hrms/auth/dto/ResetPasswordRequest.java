package com.hrms.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record ResetPasswordRequest(
        @NotBlank(message = "newPassword is required")
        String newPassword
) {
}
