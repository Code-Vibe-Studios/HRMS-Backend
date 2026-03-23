package com.hrms.master.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateTenantRequest(
        @NotBlank(message = "Tenant name is required")
        String name,

        @NotBlank(message = "tenantCode is required")
        @Pattern(regexp = "^[a-zA-Z0-9]+$", message = "tenantCode must be alphanumeric")
        @Size(max = 32, message = "tenantCode must be at most 32 characters")
        String tenantCode,

        @NotBlank(message = "Admin email is required")
        @Email(message = "Admin email must be valid")
        String adminEmail,

        @NotBlank(message = "Admin password is required")
        @Size(min = 8, message = "Admin password must be at least 8 characters")
        String adminPassword,

        @NotBlank(message = "Admin designation is required")
        String adminDesignation
) {
}
