package com.hrms.modules.leave.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.LeaveLedgerReason;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.common.service.TenantUserFilterService;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.UserRepository;
import com.hrms.modules.leave.dto.LeaveLedgerResponse;
import com.hrms.modules.leave.repository.LeaveLedgerQueryCriteria;
import com.hrms.modules.leave.repository.LeaveLedgerQueryRow;
import com.hrms.modules.leave.repository.LeaveLedgerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.UUID;

import static com.hrms.modules.leave.util.LeaveDecimalUtils.format;
import static com.hrms.modules.leave.util.LeaveDecimalUtils.scale;

@Service
@Slf4j
@RequiredArgsConstructor
public class LeaveLedgerService {

    private static final int MAX_PAGE_SIZE = 100;

    private final LeaveLedgerRepository leaveLedgerRepository;
    private final UserRepository userRepository;
    private final TenantUserFilterService tenantUserFilterService;

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public Page<LeaveLedgerResponse> getMyLedger(String month, int page, int size) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        return searchLedger(actor, month, actor.userId(), null, page, size);
    }

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public Page<LeaveLedgerResponse> getLedger(String month, String userId, String search, int page, int size) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        return searchLedger(actor, month, userId, search, page, size);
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
            throw new ApiException(HttpStatus.BAD_REQUEST, "month is required in YYYY-MM format");
        }

        try {
            YearMonth yearMonth = YearMonth.parse(month.trim());
            Instant startInclusive = yearMonth.atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);
            Instant endExclusive = yearMonth.plusMonths(1).atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);
            return new MonthRange(yearMonth, startInclusive, endExclusive);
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

    private Page<LeaveLedgerResponse> searchLedger(
            AuthenticatedUser actor,
            String month,
            String userId,
            String search,
            int page,
            int size
    ) {
        UUID tenantId = requireTenant(actor);
        ensureLedgerRole(actor.role());

        PageRequest pageable = validatePageable(page, size);
        MonthRange monthRange = resolveMonthRange(month);
        String requestedUserId = tenantUserFilterService.applyUserFilter(actor.role(), userId, actor.userId());
        UserEntity requestedUser = requestedUserId == null ? null : resolveTenantUser(tenantId, requestedUserId);
        String normalizedSearch = actor.role() == Role.EMPLOYEE ? null : normalizeSearch(search);

        log.info("API={}, role={}, userId={}, month={}", "leave-ledger", actor.role(), requestedUserId, monthRange.month());

        return leaveLedgerRepository.searchLedger(
                        new LeaveLedgerQueryCriteria(
                                tenantId,
                                actor.userId(),
                                actor.role(),
                                requestedUserId,
                                normalizedSearch,
                                monthRange.startInclusive(),
                                monthRange.endExclusive()
                        ),
                        pageable
                )
                .map(row -> toResponse(row, monthRange.month().toString(), requestedUser));
    }

    private void ensureLedgerRole(Role role) {
        if (role == Role.EMPLOYEE || role == Role.HR || role == Role.ADMIN) {
            return;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "Only EMPLOYEE, HR and ADMIN can view leave ledger");
    }

    private LeaveLedgerResponse toResponse(LeaveLedgerQueryRow row, String normalizedMonth, UserEntity requestedUser) {
        return LeaveLedgerResponse.builder()
                .month(normalizedMonth)
                .date(row.createdAt())
                .change(row.changeValue())
                .reason(row.reason())
                .description(buildDescription(row))
                .leaveTypeName(row.leaveTypeName())
                .userFullName(requestedUser != null ? requestedUser.getFullName() : row.userFullName())
                .build();
    }

    private UserEntity resolveTenantUser(UUID tenantId, String userId) {
        return userRepository.findByIdAndTenantId(userId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private String buildDescription(LeaveLedgerQueryRow row) {
        BigDecimal absoluteChange = scale(row.changeValue()).abs();
        return switch (row.reason()) {
            case ACCRUAL -> "%s leave(s) accrued for %s".formatted(format(absoluteChange), row.leaveTypeName());
            case APPLIED -> "%s leave(s) applied from %s".formatted(format(absoluteChange), row.leaveTypeName());
            case CANCELLED -> "%s leave(s) restored for cancelled %s request".formatted(format(absoluteChange), row.leaveTypeName());
            case POLICY_ADJUSTMENT -> "%s leave(s) adjusted by policy for %s".formatted(format(absoluteChange), row.leaveTypeName());
            case IMPORT -> "%s leave(s) imported for %s".formatted(format(absoluteChange), row.leaveTypeName());
        };
    }

    private record MonthRange(YearMonth month, Instant startInclusive, Instant endExclusive) {
    }
}
