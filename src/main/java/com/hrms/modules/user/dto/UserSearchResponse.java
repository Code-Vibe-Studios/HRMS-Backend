package com.hrms.modules.user.dto;

public record UserSearchResponse(
        String id,
        String fullName,
        String email
) {
}
