package com.hrms.modules.leave.dto;

import lombok.Builder;

import java.util.UUID;

@Builder
public record LeaveTypeResponse(
        UUID id,
        String name,
        Integer annualLimit,
        boolean isActive
) {
}
