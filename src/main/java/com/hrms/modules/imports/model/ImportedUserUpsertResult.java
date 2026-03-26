package com.hrms.modules.imports.model;

import java.util.List;
import java.util.Map;

public record ImportedUserUpsertResult(
        Map<String, String> userIdsByEmail,
        List<CreatedImportedUser> createdUsers,
        int createdCount,
        int reusedCount
) {
}
