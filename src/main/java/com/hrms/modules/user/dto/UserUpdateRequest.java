package com.hrms.modules.user.dto;

import com.hrms.common.enums.Role;

public record UserUpdateRequest(
        Role role,
        String designation
) {
}
