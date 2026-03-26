package com.hrms.modules.leave.dto;

import com.hrms.common.enums.LeaveLedgerReason;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;

@Builder
public record LeaveLedgerResponse(
        String month,
        Instant date,
        BigDecimal change,
        LeaveLedgerReason reason,
        String description,
        String leaveTypeName,
        String userFullName
) {
}
