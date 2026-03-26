package com.hrms.modules.imports.dto;

public record ImportBatchErrorResponse(
        String stage,
        Integer rowNumber,
        String message
) {
}
