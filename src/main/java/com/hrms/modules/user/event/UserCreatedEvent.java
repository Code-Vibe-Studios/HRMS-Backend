package com.hrms.modules.user.event;

import java.time.LocalDate;
import java.util.UUID;

public record UserCreatedEvent(
        UUID tenantId,
        String userId,
        LocalDate joiningDate
) {
}
