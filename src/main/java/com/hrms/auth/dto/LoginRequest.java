package com.hrms.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        String email,

        @NotBlank(message = "Password is required")
        String password,

        // Required for all tenant users. SUPER_ADMIN may authenticate without tenantCode.
        @Pattern(regexp = "^[a-zA-Z0-9]*$", message = "tenantCode must be alphanumeric")
        @Size(max = 32, message = "tenantCode must be at most 32 characters")
        String tenantCode
) {
}
