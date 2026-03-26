package com.hrms.modules.imports.model;

public enum ImportBatchStatus {
    VALIDATING,
    PROCESSING_USERS,
    PROCESSING_ATTENDANCE,
    PROCESSING_LEAVE_LEDGER,
    RECONCILING,
    COMPLETED,
    FAILED
}
