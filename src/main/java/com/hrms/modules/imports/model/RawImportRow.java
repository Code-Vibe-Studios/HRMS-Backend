package com.hrms.modules.imports.model;

import java.util.Map;

public record RawImportRow(
        int rowNumber,
        Map<String, String> values
) {
}
