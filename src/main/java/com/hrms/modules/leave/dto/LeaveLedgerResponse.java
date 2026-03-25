package com.hrms.modules.leave.dto;

import com.hrms.common.enums.LeaveLedgerReason;
import lombok.Builder;

import java.time.Instant;

@Builder
public record LeaveLedgerResponse(
        Instant date,
        Integer change,
        LeaveLedgerReason reason,
        String description,
        String leaveTypeName,
        String userFullName
) {
}
