package com.hrms.modules.user.dto;

import com.hrms.common.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record CreateUserRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        String email,

        @NotBlank(message = "fullName is required")
        @Size(min = 2, message = "fullName must be at least 2 characters")
        String fullName,

        @NotBlank(message = "Password is required")
        @Size(min = 8, message = "Password must be at least 8 characters")
        String password,

        @NotNull(message = "Role is required")
        Role role,

        @PastOrPresent(message = "joiningDate cannot be in the future")
        LocalDate joiningDate,

        @NotBlank(message = "Designation is required")
        String designation
) {
}
