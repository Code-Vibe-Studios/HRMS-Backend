package com.hrms.modules.imports.model;

import java.time.LocalDate;

public record CreatedImportedUser(
        String userId,
        LocalDate joiningDate
) {
}
