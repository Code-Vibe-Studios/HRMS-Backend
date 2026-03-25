package com.hrms.modules.user.dto;

import com.hrms.common.enums.Role;

import jakarta.validation.constraints.Size;

public record UserUpdateRequest(
        @Size(min = 2, message = "fullName must be at least 2 characters")
        String fullName,
        Role role,
        String designation
) {
}
