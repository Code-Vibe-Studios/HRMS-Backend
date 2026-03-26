package com.hrms.common.service;

import com.hrms.common.enums.Role;
import org.springframework.stereotype.Service;

@Service
public class TenantUserFilterService {

    public String applyUserFilter(Role role, String requestedUserId, String currentUserId) {
        if (role == Role.EMPLOYEE) {
            return currentUserId;
        }
        return normalizeOptional(requestedUserId);
    }

    private String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
