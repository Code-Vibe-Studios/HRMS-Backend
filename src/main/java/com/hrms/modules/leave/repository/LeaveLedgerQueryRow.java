package com.hrms.modules.leave.repository;

import com.hrms.common.enums.LeaveLedgerReason;

import java.time.Instant;

public record LeaveLedgerQueryRow(
        String userId,
        Integer changeValue,
        LeaveLedgerReason reason,
        String referenceId,
        Instant createdAt,
        String leaveTypeName,
        String userFullName
) {
}
