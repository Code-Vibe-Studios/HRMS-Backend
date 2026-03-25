package com.hrms.modules.leave.repository;

import com.hrms.common.enums.Role;

import java.time.Instant;
import java.util.UUID;

public record LeaveLedgerQueryCriteria(
        UUID tenantId,
        String actorUserId,
        Role actorRole,
        String requestedUserId,
        String search,
        Instant startInclusive,
        Instant endExclusive
) {
}
