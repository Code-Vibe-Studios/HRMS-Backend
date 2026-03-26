package com.hrms.modules.imports.model;

public record ImportValidationIssue(
        Integer rowNumber,
        String message
) {
}
