package com.hrms.modules.leave.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.LeaveLedgerReason;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.modules.leave.dto.LeaveLedgerResponse;
import com.hrms.modules.leave.repository.LeaveLedgerQueryCriteria;
import com.hrms.modules.leave.repository.LeaveLedgerQueryRow;
import com.hrms.modules.leave.repository.LeaveLedgerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LeaveLedgerService {

    private static final int MAX_PAGE_SIZE = 100;

    private final LeaveLedgerRepository leaveLedgerRepository;

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public Page<LeaveLedgerResponse> getMyLedger(String month, int page, int size) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        UUID tenantId = requireTenant(actor);
        PageRequest pageable = validatePageable(page, size);
        MonthRange monthRange = resolveMonthRange(month);

        return leaveLedgerRepository.searchLedger(
                        new LeaveLedgerQueryCriteria(
                                tenantId,
                                actor.userId(),
                                Role.EMPLOYEE,
                                null,
                                null,
                                monthRange.startInclusive(),
                                monthRange.endExclusive()
                        ),
                        pageable
                )
                .map(this::toResponse);
    }

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public Page<LeaveLedgerResponse> getLedger(String month, String userId, String search, int page, int size) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        UUID tenantId = requireTenant(actor);
        if (actor.role() != Role.HR && actor.role() != Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only HR and ADMIN can view tenant leave ledger");
        }

        PageRequest pageable = validatePageable(page, size);
        MonthRange monthRange = resolveMonthRange(month);

        return leaveLedgerRepository.searchLedger(
                        new LeaveLedgerQueryCriteria(
                                tenantId,
                                actor.userId(),
                                actor.role(),
                                normalizeOptional(userId),
                                normalizeSearch(search),
                                monthRange.startInclusive(),
                                monthRange.endExclusive()
                        ),
                        pageable
                )
                .map(this::toResponse);
    }

    private UUID requireTenant(AuthenticatedUser actor) {
        if (actor.tenantId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Operation is only allowed for tenant users");
        }
        return actor.tenantId();
    }

    private PageRequest validatePageable(int page, int size) {
        if (page < 0 || size <= 0 || size > MAX_PAGE_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid pagination parameters");
        }
        return PageRequest.of(page, size);
    }

    private MonthRange resolveMonthRange(String month) {
        if (month == null || month.isBlank()) {
            return new MonthRange(null, null);
        }

        try {
            YearMonth yearMonth = YearMonth.parse(month.trim());
            Instant startInclusive = yearMonth.atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);
            Instant endExclusive = yearMonth.plusMonths(1).atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);
            return new MonthRange(startInclusive, endExclusive);
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "month must be in YYYY-MM format");
        }
    }

    private String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private String normalizeSearch(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }
        return "%" + search.trim() + "%";
    }

    private LeaveLedgerResponse toResponse(LeaveLedgerQueryRow row) {
        return LeaveLedgerResponse.builder()
                .date(row.createdAt())
                .change(row.changeValue())
                .reason(row.reason())
                .description(buildDescription(row))
                .leaveTypeName(row.leaveTypeName())
                .userFullName(row.userFullName())
                .build();
    }

    private String buildDescription(LeaveLedgerQueryRow row) {
        int absoluteChange = Math.abs(row.changeValue());
        return switch (row.reason()) {
            case ACCRUAL -> "%d leave(s) accrued for %s".formatted(absoluteChange, row.leaveTypeName());
            case APPLIED -> "%d leave(s) applied from %s".formatted(absoluteChange, row.leaveTypeName());
            case CANCELLED -> "%d leave(s) restored for cancelled %s request".formatted(absoluteChange, row.leaveTypeName());
            case POLICY_ADJUSTMENT -> "%d leave(s) adjusted by policy for %s".formatted(absoluteChange, row.leaveTypeName());
        };
    }

    private record MonthRange(Instant startInclusive, Instant endExclusive) {
    }
}
