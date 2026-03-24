package com.hrms.modules.user.dto;

import lombok.Builder;

@Builder
public record HrUserOptionResponse(
        String id,
        String name,
        String email
) {
}
