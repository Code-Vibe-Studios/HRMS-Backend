package com.hrms.modules.imports.model;

import com.hrms.common.enums.Role;

import java.time.LocalDate;

public record UserImportRecord(
        String fullName,
        String email,
        LocalDate joiningDate,
        Role role,
        String designation
) {
}
