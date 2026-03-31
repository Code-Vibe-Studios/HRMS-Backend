package com.hrms.modules.attendance.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.AttendanceStatus;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.common.service.TenantUserFilterService;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.UserRepository;
import com.hrms.modules.attendance.dto.AttendanceReportResponse;
import com.hrms.modules.attendance.dto.AttendanceResponse;
import com.hrms.modules.attendance.entity.AttendanceEntity;
import com.hrms.modules.attendance.entity.AttendanceSummaryEntity;
import com.hrms.modules.attendance.repository.AttendanceRepository;
import com.hrms.modules.attendance.repository.AttendanceSummaryRepository;
import com.hrms.modules.attendance.repository.projection.AttendanceStatusCountProjection;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AttendanceService {

    private static final Logger log = LoggerFactory.getLogger(AttendanceService.class);
    private static final BigDecimal FULL_DAY_THRESHOLD_HOURS = BigDecimal.valueOf(8);
    private static final BigDecimal HALF_DAY_PRESENT_FACTOR = BigDecimal.valueOf(0.5);
    private static final Clock UTC_CLOCK = Clock.systemUTC();

    private final AttendanceRepository attendanceRepository;
    private final AttendanceSummaryRepository attendanceSummaryRepository;
    private final UserRepository userRepository;
    private final TenantUserFilterService tenantUserFilterService;

    @Transactional(transactionManager = "tenantTransactionManager")
    public AttendanceResponse clockIn() {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        ensureTenantUser(actor);

        if (actor.role() != Role.EMPLOYEE && actor.role() != Role.HR) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only EMPLOYEE and HR can clock in");
        }

        LocalDate today = today();
        Instant now = now();

        attendanceRepository.findByUserIdAndDate(actor.userId(), today)
                .ifPresent(existing -> {
                    throw new ApiException(HttpStatus.CONFLICT, "Already clocked in for today");
                });

        try {
            AttendanceEntity attendance = attendanceRepository.save(AttendanceEntity.builder()
                    .id(UUID.randomUUID())
                    .userId(actor.userId())
                    .date(today)
                    .clockInTime(now)
                    .clockOutTime(null)
                    .workedHours(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                    .status(AttendanceStatus.HALF_DAY)
                    .build());
            return toResponse(attendance);
        } catch (DataIntegrityViolationException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "Already clocked in for today");
        }
    }

    @Transactional(transactionManager = "tenantTransactionManager")
    public AttendanceResponse clockOut() {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        ensureTenantUser(actor);

        if (actor.role() != Role.EMPLOYEE && actor.role() != Role.HR) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only EMPLOYEE and HR can clock out");
        }

        LocalDate today = today();
        Instant now = now();

        AttendanceEntity attendance = attendanceRepository.findByUserIdAndDateForUpdate(actor.userId(), today)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "No clock-in found"));

        if (attendance.getClockInTime() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "No clock-in found");
        }

        if (attendance.getClockOutTime() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "Already clocked out");
        }

        BigDecimal workedHours = calculateWorkedHours(attendance.getClockInTime(), now);
        AttendanceStatus status = workedHours.compareTo(FULL_DAY_THRESHOLD_HOURS) >= 0
                ? AttendanceStatus.PRESENT
                : AttendanceStatus.HALF_DAY;

        attendance.setClockOutTime(now);
        attendance.setWorkedHours(workedHours);
        attendance.setStatus(status);

        AttendanceEntity updated = attendanceRepository.save(attendance);
        return toResponse(updated);
    }

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public AttendanceResponse getTodayAttendance() {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        ensureTenantUser(actor);

        LocalDate today = today();
        return attendanceRepository.findByUserIdAndDate(actor.userId(), today)
                .map(this::toResponse)
                .orElseGet(() -> AttendanceResponse.builder()
                        .userId(actor.userId())
                        .date(today)
                        .clockInTime(null)
                        .clockOutTime(null)
                        .workedHours(null)
                        .status(null)
                        .build());
    }

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public AttendanceReportResponse getAttendanceReport(String month) {
        return getAttendanceReport(month, null);
    }

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public AttendanceReportResponse getAttendanceReport(String month, String userId) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        ensureTenantUser(actor);
        ensureReportRole(actor.role());

        YearMonth reportMonth = resolveReportMonth(month);
        String resolvedUserId = tenantUserFilterService.applyUserFilter(actor.role(), userId, actor.userId());
        String normalizedMonth = reportMonth.toString();
        log.info("API={}, role={}, userId={}, month={}", "attendance-report", actor.role(), resolvedUserId, normalizedMonth);

        LocalDate reportMonthDate = reportMonth.atDay(1);
        if (resolvedUserId != null) {
            return buildUserReport(actor, resolvedUserId, reportMonthDate, normalizedMonth);
        }

        return buildTeamReport(actor, reportMonthDate, normalizedMonth);
    }

    private void ensureReportRole(Role role) {
        if (role == Role.EMPLOYEE || role == Role.HR || role == Role.ADMIN) {
            return;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "Only EMPLOYEE, HR and ADMIN can access attendance analytics");
    }

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public AttendanceReportResponse getMyMonthlyAttendanceReport() {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        ensureTenantUser(actor);
        YearMonth currentMonth = YearMonth.from(today());
        return buildUserReport(actor, actor.userId(), currentMonth.atDay(1), currentMonth.toString());
    }

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public List<AttendanceResponse> getMyAttendance(LocalDate fromDate, LocalDate toDate) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        ensureTenantUser(actor);

        List<AttendanceEntity> records = resolveAttendanceByUserAndDateRange(actor.userId(), fromDate, toDate);
        return records.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public List<AttendanceResponse> getAttendance(LocalDate date, String userId) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        ensureTenantUser(actor);

        if (actor.role() != Role.HR && actor.role() != Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only HR and ADMIN can view tenant attendance");
        }

        List<AttendanceEntity> records = new ArrayList<>();
        if (actor.role() == Role.HR) {
            LocalDate today = today();
            if (date != null && !date.equals(today)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "HR can view team attendance for today only");
            }

            if (userId != null && !userId.isBlank()) {
                attendanceRepository.findByUserIdAndDate(userId, today).ifPresent(records::add);
            } else {
                records = attendanceRepository.findAllByDateOrderByUserIdAsc(today);
            }
        } else if (date != null && userId != null && !userId.isBlank()) {
            attendanceRepository.findByUserIdAndDate(userId, date).ifPresent(records::add);
        } else if (date != null) {
            records = attendanceRepository.findAllByDateOrderByUserIdAsc(date);
        } else if (userId != null && !userId.isBlank()) {
            records = attendanceRepository.findAllByUserIdOrderByDateDesc(userId);
        } else {
            records = attendanceRepository.findAll();
            records.sort((left, right) -> right.getDate().compareTo(left.getDate()));
        }

        return records.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public List<AttendanceResponse> getRecentAttendance(String userId, int limit) {
        List<AttendanceEntity> records = attendanceRepository.findTop7ByUserIdOrderByDateDescCreatedAtDesc(userId);
        if (limit >= records.size()) {
            return records.stream().map(this::toResponse).toList();
        }
        return records.subList(0, limit).stream().map(this::toResponse).toList();
    }

    private List<AttendanceEntity> resolveAttendanceByUserAndDateRange(String userId, LocalDate fromDate, LocalDate toDate) {
        if (fromDate == null && toDate == null) {
            return attendanceRepository.findAllByUserIdOrderByDateDesc(userId);
        }

        LocalDate effectiveFrom = fromDate != null ? fromDate : LocalDate.of(1970, 1, 1);
        LocalDate effectiveTo = toDate != null ? toDate : today();
        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "fromDate cannot be after toDate");
        }

        return attendanceRepository.findAllByUserIdAndDateBetweenOrderByDateDesc(userId, effectiveFrom, effectiveTo);
    }

    private BigDecimal calculateWorkedHours(Instant start, Instant end) {
        Duration duration = Duration.between(start, end);
        double hours = duration.toMinutes() / 60.0d;
        return BigDecimal.valueOf(hours).setScale(2, RoundingMode.HALF_UP);
    }

    private LocalDate today() {
        return LocalDate.now(UTC_CLOCK);
    }

    private Instant now() {
        return Instant.now(UTC_CLOCK);
    }

    private void ensureTenantUser(AuthenticatedUser actor) {
        if (actor.tenantId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Operation is only allowed for tenant users");
        }
    }

    private AttendanceReportResponse buildUserReport(
            AuthenticatedUser actor,
            String userId,
            LocalDate month,
            String normalizedMonth
    ) {
        UserEntity user = resolveTenantUser(actor, userId);
        AttendanceTotals totals = attendanceSummaryRepository.findByUserIdAndMonth(userId, month)
                .map(summary -> aggregateMonthlySummary(
                        List.of(summary),
                        "tenantId=%s, userId=%s, month=%s".formatted(actor.tenantId(), userId, month)
                ))
                .orElseGet(() -> {
                    log.info(
                            "Falling back to raw attendance rows for monthly report: tenantId={}, userId={}, month={}",
                            actor.tenantId(),
                            userId,
                            month
                    );
                    return aggregateRecordedAttendance(
                            attendanceRepository.countByStatusBetweenDatesForUser(userId, month, month.withDayOfMonth(month.lengthOfMonth()))
                    );
                });
        return toMonthlyReportResponse(totals, user.getFullName(), normalizedMonth);
    }

    private AttendanceReportResponse buildTeamReport(AuthenticatedUser actor, LocalDate month, String normalizedMonth) {
        List<String> userIds = userRepository.findAllByTenantId(actor.tenantId())
                .stream()
                .map(UserEntity::getId)
                .toList();
        if (userIds.isEmpty()) {
            return emptyReport(null, normalizedMonth);
        }

        List<AttendanceSummaryEntity> summaries = attendanceSummaryRepository.findAllByMonthAndUserIdIn(month, userIds);
        AttendanceTotals totals = aggregateMonthlySummary(
                summaries,
                "tenantId=%s, month=%s".formatted(actor.tenantId(), month)
        );

        Set<String> summarizedUserIds = summaries.stream()
                .map(AttendanceSummaryEntity::getUserId)
                .collect(HashSet::new, Set::add, Set::addAll);
        List<String> usersMissingSummary = userIds.stream()
                .filter(userId -> !summarizedUserIds.contains(userId))
                .toList();

        if (!usersMissingSummary.isEmpty()) {
            log.info(
                    "Falling back to raw attendance rows for team monthly report: tenantId={}, month={}, missingUserCount={}",
                    actor.tenantId(),
                    month,
                    usersMissingSummary.size()
            );
            totals = totals.add(aggregateRecordedAttendance(
                    attendanceRepository.countByStatusBetweenDatesForUsers(
                            usersMissingSummary,
                            month,
                            month.withDayOfMonth(month.lengthOfMonth())
                    )
            ));
        }

        return toMonthlyReportResponse(totals, null, normalizedMonth);
    }

    private AttendanceTotals aggregateMonthlySummary(
            List<AttendanceSummaryEntity> summaries,
            String context
    ) {
        if (summaries == null || summaries.isEmpty()) {
            return AttendanceTotals.empty();
        }

        long present = 0;
        long absent = 0;
        long halfDay = 0;
        long total = 0;

        for (AttendanceSummaryEntity summary : summaries) {
            long summaryPresent = safeCount(summary.getPresentCount());
            long summaryAbsent = safeCount(summary.getAbsentCount());
            long summaryHalfDay = safeCount(summary.getHalfDayCount());
            long summaryTotal = safeCount(summary.getTotalCount());

            if (summaryPresent + summaryAbsent + summaryHalfDay != summaryTotal) {
                log.warn(
                        "Attendance summary total mismatch for {} and summaryId={}: present={}, absent={}, halfDay={}, total={}",
                        context,
                        summary.getId(),
                        summaryPresent,
                        summaryAbsent,
                        summaryHalfDay,
                        summaryTotal
                );
            }

            present += summaryPresent;
            absent += summaryAbsent;
            halfDay += summaryHalfDay;
            total += summaryTotal;
        }

        return new AttendanceTotals(present, absent, halfDay, total);
    }

    private AttendanceTotals aggregateRecordedAttendance(List<AttendanceStatusCountProjection> counts) {
        if (counts == null || counts.isEmpty()) {
            return AttendanceTotals.empty();
        }

        long present = 0;
        long halfDay = 0;
        for (AttendanceStatusCountProjection count : counts) {
            if (count.getStatus() == AttendanceStatus.PRESENT) {
                present += count.getCount();
            } else if (count.getStatus() == AttendanceStatus.HALF_DAY) {
                halfDay += count.getCount();
            }
        }

        long total = present + halfDay;
        return new AttendanceTotals(present, 0, halfDay, total);
    }

    private AttendanceReportResponse toMonthlyReportResponse(
            AttendanceTotals totals,
            String userFullName,
            String normalizedMonth
    ) {
        return AttendanceReportResponse.builder()
                .month(normalizedMonth)
                .present(totals.present())
                .absent(totals.absent())
                .halfDay(totals.halfDay())
                .total(totals.total())
                .effectivePresent(calculateEffectivePresent(totals.present(), totals.halfDay()))
                .userFullName(userFullName)
                .build();
    }

    private AttendanceReportResponse emptyReport(String userFullName, String normalizedMonth) {
        return toMonthlyReportResponse(AttendanceTotals.empty(), userFullName, normalizedMonth);
    }

    private YearMonth resolveReportMonth(String month) {
        if (month == null || month.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "month is required in YYYY-MM format");
        }

        try {
            return YearMonth.parse(month.trim());
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "month must be in YYYY-MM format");
        }
    }

    private BigDecimal calculateEffectivePresent(long present, long halfDay) {
        return BigDecimal.valueOf(present)
                .add(BigDecimal.valueOf(halfDay).multiply(HALF_DAY_PRESENT_FACTOR))
                .setScale(1, RoundingMode.HALF_UP);
    }

    private UserEntity resolveTenantUser(AuthenticatedUser actor, String userId) {
        return userRepository.findByIdAndTenantId(userId, actor.tenantId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private long safeCount(Integer value) {
        return value == null ? 0 : value.longValue();
    }

    private AttendanceResponse toResponse(AttendanceEntity entity) {
        return AttendanceResponse.builder()
                .id(entity.getId())
                .userId(entity.getUserId())
                .date(entity.getDate())
                .clockInTime(entity.getClockInTime())
                .clockOutTime(entity.getClockOutTime())
                .workedHours(entity.getWorkedHours())
                .status(entity.getStatus())
                .build();
    }

    private record AttendanceTotals(long present, long absent, long halfDay, long total) {

        private static AttendanceTotals empty() {
            return new AttendanceTotals(0, 0, 0, 0);
        }

        private AttendanceTotals add(AttendanceTotals other) {
            return new AttendanceTotals(
                    present + other.present,
                    absent + other.absent,
                    halfDay + other.halfDay,
                    total + other.total
            );
        }
    }
}
