package com.hrms.modules.attendance.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.AttendanceStatus;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.common.service.TenantUserFilterService;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.UserRepository;
import com.hrms.modules.attendance.dto.AttendanceDaywiseExportRow;
import com.hrms.modules.attendance.dto.AttendanceExportRequest;
import com.hrms.modules.attendance.dto.AttendanceExportRow;
import com.hrms.modules.attendance.dto.AttendanceReportResponse;
import com.hrms.modules.attendance.dto.AttendanceResponse;
import com.hrms.modules.attendance.entity.AttendanceEntity;
import com.hrms.modules.attendance.entity.AttendanceSummaryEntity;
import com.hrms.modules.attendance.repository.AttendanceRepository;
import com.hrms.modules.attendance.repository.AttendanceSummaryRepository;
import com.hrms.modules.attendance.repository.projection.AttendanceDaywiseAggregateProjection;
import com.hrms.modules.attendance.repository.projection.AttendanceMonthlyAggregateProjection;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.io.OutputStream;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class AttendanceService {

    private static final Logger log = LoggerFactory.getLogger(AttendanceService.class);
    private static final BigDecimal FULL_DAY_THRESHOLD_HOURS = BigDecimal.valueOf(8);
    private static final BigDecimal HALF_DAY_PRESENT_FACTOR = BigDecimal.valueOf(0.5);
    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");
    private static final LocalTime AUTO_CLOCK_OUT_TIME = LocalTime.of(23, 59);
    private static final String DAYWISE_SUMMARY_NOTE_DATE = "N/A";
    private static final String DAYWISE_SUMMARY_NOTE_NAME = "Summary fallback used";
    private static final String DAYWISE_SUMMARY_NOTE_EMAIL =
            "Daywise attendance is not available for bulk-uploaded monthly summary data";

    private final AttendanceRepository attendanceRepository;
    private final AttendanceSummaryRepository attendanceSummaryRepository;
    private final UserRepository userRepository;
    private final TenantUserFilterService tenantUserFilterService;
    private final AttendanceExcelExportService attendanceExcelExportService;

    @Transactional(transactionManager = "tenantTransactionManager")
    public AttendanceResponse clockIn() {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        ensureTenantUser(actor);

        if (actor.role() != Role.EMPLOYEE && actor.role() != Role.HR) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only EMPLOYEE and HR can clock in");
        }

        ZonedDateTime istNow = now();
        LocalDate attendanceDate = istNow.toLocalDate();
        LocalDateTime clockIn = istNow.toLocalDateTime();

        attendanceRepository.findByUserIdAndAttendanceDate(actor.userId(), attendanceDate)
                .ifPresent(existing -> {
                    throw new ApiException(HttpStatus.CONFLICT, "Already clocked in for today");
                });

        autoClosePreviousDayAttendance(actor.userId(), attendanceDate);

        try {
            AttendanceEntity attendance = attendanceRepository.save(AttendanceEntity.builder()
                    .id(UUID.randomUUID())
                    .userId(actor.userId())
                    .attendanceDate(attendanceDate)
                    .clockIn(clockIn)
                    .clockOut(null)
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

        ZonedDateTime istNow = now();
        LocalDate attendanceDate = istNow.toLocalDate();
        LocalDateTime clockOut = istNow.toLocalDateTime();

        AttendanceEntity attendance = attendanceRepository.findByUserIdAndAttendanceDateForUpdate(actor.userId(), attendanceDate)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "No clock-in found"));

        if (attendance.getClockIn() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "No clock-in found");
        }

        if (attendance.getClockOut() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "Already clocked out");
        }

        BigDecimal workedHours = calculateWorkedHours(attendance.getClockIn(), clockOut);
        AttendanceStatus status = workedHours.compareTo(FULL_DAY_THRESHOLD_HOURS) >= 0
                ? AttendanceStatus.PRESENT
                : AttendanceStatus.HALF_DAY;

        attendance.setClockOut(clockOut);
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
        return attendanceRepository.findByUserIdAndAttendanceDate(actor.userId(), today)
                .map(this::toResponse)
                .orElseGet(() -> AttendanceResponse.builder()
                        .userId(actor.userId())
                        .attendanceDate(today)
                        .clockIn(null)
                        .clockOut(null)
                        .workedHours(null)
                        .status(null)
                        .build());
    }

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public AttendanceReportResponse getAttendanceReport(LocalDate fromDate, LocalDate toDate, String userId) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        ensureTenantUser(actor);
        ensureReportRole(actor.role());

        AttendanceDateRange range = resolveDateRange(fromDate, toDate);
        String resolvedUserId = tenantUserFilterService.applyUserFilter(actor.role(), userId, actor.userId());
        log.info(
                "API={}, role={}, userId={}, fromDate={}, toDate={}",
                "attendance-report",
                actor.role(),
                resolvedUserId,
                range.fromDate(),
                range.toDate()
        );

        return buildDateRangeReport(actor, range, resolvedUserId);
    }

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public void exportAttendanceReport(AuthenticatedUser actor, AttendanceExportRequest request, OutputStream outputStream) {
        ensureTenantUser(actor);
        ensureReportRole(actor.role());

        AttendanceDateRange range = resolveDateRange(request.fromDate(), request.toDate());
        String resolvedUserId = tenantUserFilterService.applyUserFilter(actor.role(), request.userId(), actor.userId());
        log.info(
                "API={}, role={}, userId={}, fromDate={}, toDate={}",
                "attendance-export",
                actor.role(),
                resolvedUserId,
                range.fromDate(),
                range.toDate()
        );

        List<UserEntity> scopedUsers = resolveScopedUsers(actor, resolvedUserId);
        List<String> userIds = scopedUsers.stream().map(UserEntity::getId).toList();
        Map<String, UserEntity> usersById = indexUsersById(scopedUsers);
        ResolvedMonthwiseAttendance monthwiseAttendance = resolveMonthwiseAttendance(userIds, range);
        try (
                Stream<AttendanceDaywiseExportRow> daywiseRows = streamDaywiseExportRows(
                        userIds,
                        range,
                        usersById,
                        monthwiseAttendance.usedSummaryFallback()
                );
                Stream<AttendanceExportRow> monthwiseRows = streamMonthwiseExportRows(monthwiseAttendance.rows(), usersById)
        ) {
            attendanceExcelExportService.writeReport(outputStream, daywiseRows, monthwiseRows);
        }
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
        AttendanceDateRange range = new AttendanceDateRange(
                currentMonth.atDay(1),
                currentMonth.atEndOfMonth()
        );
        return buildDateRangeReport(actor, range, actor.userId());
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
                attendanceRepository.findByUserIdAndAttendanceDate(userId, today).ifPresent(records::add);
            } else {
                records = attendanceRepository.findAllByAttendanceDateOrderByUserIdAsc(today);
            }
        } else if (date != null && userId != null && !userId.isBlank()) {
            attendanceRepository.findByUserIdAndAttendanceDate(userId, date).ifPresent(records::add);
        } else if (date != null) {
            records = attendanceRepository.findAllByAttendanceDateOrderByUserIdAsc(date);
        } else if (userId != null && !userId.isBlank()) {
            records = attendanceRepository.findAllByUserIdOrderByAttendanceDateDesc(userId);
        } else {
            records = attendanceRepository.findAll();
            records.sort((left, right) -> right.getAttendanceDate().compareTo(left.getAttendanceDate()));
        }

        return records.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public List<AttendanceResponse> getRecentAttendance(String userId, int limit) {
        List<AttendanceEntity> records = attendanceRepository.findTop7ByUserIdOrderByAttendanceDateDescCreatedAtDesc(userId);
        if (limit >= records.size()) {
            return records.stream().map(this::toResponse).toList();
        }
        return records.subList(0, limit).stream().map(this::toResponse).toList();
    }

    private List<AttendanceEntity> resolveAttendanceByUserAndDateRange(String userId, LocalDate fromDate, LocalDate toDate) {
        if (fromDate == null && toDate == null) {
            return attendanceRepository.findAllByUserIdOrderByAttendanceDateDesc(userId);
        }

        LocalDate effectiveFrom = fromDate != null ? fromDate : LocalDate.of(1970, 1, 1);
        LocalDate effectiveTo = toDate != null ? toDate : today();
        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "fromDate cannot be after toDate");
        }

        return attendanceRepository.findAllByUserIdAndAttendanceDateBetweenOrderByAttendanceDateDesc(
                userId,
                effectiveFrom,
                effectiveTo
        );
    }

    private void autoClosePreviousDayAttendance(String userId, LocalDate attendanceDate) {
        LocalDate previousDate = attendanceDate.minusDays(1);
        attendanceRepository.findByUserIdAndAttendanceDateForUpdate(userId, previousDate)
                .filter(previousAttendance -> previousAttendance.getClockIn() != null && previousAttendance.getClockOut() == null)
                .ifPresent(previousAttendance -> {
                    LocalDateTime autoClockOut = LocalDateTime.of(previousDate, AUTO_CLOCK_OUT_TIME);
                    if (previousAttendance.getClockIn().isAfter(autoClockOut)) {
                        autoClockOut = previousAttendance.getClockIn();
                    }

                    previousAttendance.setClockOut(autoClockOut);
                    previousAttendance.setWorkedHours(calculateWorkedHours(previousAttendance.getClockIn(), autoClockOut));
                    previousAttendance.setStatus(AttendanceStatus.PRESENT);
                    attendanceRepository.save(previousAttendance);
                });
    }

    private BigDecimal calculateWorkedHours(LocalDateTime start, LocalDateTime end) {
        Duration duration = Duration.between(start, end);
        double hours = duration.toMinutes() / 60.0d;
        return BigDecimal.valueOf(hours).setScale(2, RoundingMode.HALF_UP);
    }

    private LocalDate today() {
        return now().toLocalDate();
    }

    private ZonedDateTime now() {
        return ZonedDateTime.now(IST_ZONE);
    }

    private void ensureTenantUser(AuthenticatedUser actor) {
        if (actor.tenantId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Operation is only allowed for tenant users");
        }
    }

    private AttendanceReportResponse buildDateRangeReport(
            AuthenticatedUser actor,
            AttendanceDateRange range,
            String userId
    ) {
        List<UserEntity> scopedUsers = resolveScopedUsers(actor, userId);
        List<String> userIds = scopedUsers.stream().map(UserEntity::getId).toList();
        AttendanceTotals totals = sumAttendanceTotals(resolveMonthwiseAttendance(userIds, range).rows());
        String userFullName = userId != null && !scopedUsers.isEmpty() ? scopedUsers.get(0).getFullName() : null;
        return toPeriodReportResponse(totals, userFullName, range.fromDate(), range.toDate());
    }

    private AttendanceReportResponse toPeriodReportResponse(
            AttendanceTotals totals,
            String userFullName,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        return AttendanceReportResponse.builder()
                .fromDate(fromDate)
                .toDate(toDate)
                .present(totals.present())
                .absent(totals.absent())
                .halfDay(totals.halfDay())
                .total(totals.total())
                .effectivePresent(calculateEffectivePresent(totals.present(), totals.halfDay()))
                .userFullName(userFullName)
                .build();
    }

    private AttendanceDateRange resolveDateRange(LocalDate fromDate, LocalDate toDate) {
        if (fromDate == null || toDate == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "fromDate and toDate are required together");
        }
        if (fromDate.isAfter(toDate)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "fromDate cannot be after toDate");
        }
        if (toDate.isAfter(fromDate.plusYears(1))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Date range cannot exceed 1 year");
        }

        return new AttendanceDateRange(fromDate, toDate);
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

    private List<UserEntity> resolveScopedUsers(AuthenticatedUser actor, String userId) {
        if (userId != null) {
            return List.of(resolveTenantUser(actor, userId));
        }
        return userRepository.findAllByTenantId(actor.tenantId());
    }

    private Map<String, UserEntity> indexUsersById(List<UserEntity> scopedUsers) {
        Map<String, UserEntity> usersById = new LinkedHashMap<>();
        for (UserEntity scopedUser : scopedUsers) {
            usersById.put(scopedUser.getId(), scopedUser);
        }
        return usersById;
    }

    private AttendanceTotals sumAttendanceTotals(List<ResolvedMonthwiseAttendanceRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return AttendanceTotals.empty();
        }

        long present = 0;
        long absent = 0;
        long halfDay = 0;
        long total = 0;

        for (ResolvedMonthwiseAttendanceRow row : rows) {
            present += row.present();
            absent += row.absent();
            halfDay += row.halfDay();
            total += row.total();
        }

        return new AttendanceTotals(present, absent, halfDay, total);
    }

    private ResolvedMonthwiseAttendance resolveMonthwiseAttendance(
            List<String> userIds,
            AttendanceDateRange range
    ) {
        if (userIds == null || userIds.isEmpty()) {
            return ResolvedMonthwiseAttendance.empty();
        }

        Map<UserMonthKey, ResolvedMonthwiseAttendanceRow> rowsByKey = new LinkedHashMap<>();
        try (Stream<AttendanceMonthlyAggregateProjection> rawRows = openRawMonthwiseAggregateStream(userIds, range)) {
            rawRows.forEach(row -> {
                LocalDate monthStart = YearMonth.parse(row.getMonthLabel()).atDay(1);
                rowsByKey.put(
                        new UserMonthKey(row.getUserId(), monthStart),
                        new ResolvedMonthwiseAttendanceRow(
                                row.getUserId(),
                                monthStart,
                                row.getPresentCount(),
                                row.getAbsentCount(),
                                row.getHalfDayCount(),
                                row.getTotalCount()
                        )
                );
            });
        }

        boolean usedSummaryFallback = false;
        List<LocalDate> fullyCoveredMonths = resolveFullyCoveredMonths(range);
        if (!fullyCoveredMonths.isEmpty()) {
            for (AttendanceSummaryEntity summary : attendanceSummaryRepository.findAllByUserIdInAndMonthIn(userIds, fullyCoveredMonths)) {
                UserMonthKey key = new UserMonthKey(summary.getUserId(), summary.getMonth());
                if (rowsByKey.containsKey(key)) {
                    continue;
                }
                rowsByKey.put(key, toResolvedMonthwiseAttendanceRow(summary));
                usedSummaryFallback = true;
            }
        }

        List<ResolvedMonthwiseAttendanceRow> rows = rowsByKey.values().stream()
                .sorted((left, right) -> {
                    int monthCompare = left.monthStart().compareTo(right.monthStart());
                    if (monthCompare != 0) {
                        return monthCompare;
                    }
                    return left.userId().compareTo(right.userId());
                })
                .toList();

        if (usedSummaryFallback) {
            log.info(
                    "Using attendance_summary fallback for report/export: fromDate={}, toDate={}, userCount={}, resolvedMonthRows={}",
                    range.fromDate(),
                    range.toDate(),
                    userIds.size(),
                    rows.size()
            );
        }

        return new ResolvedMonthwiseAttendance(rows, usedSummaryFallback);
    }

    private Stream<AttendanceMonthlyAggregateProjection> openRawMonthwiseAggregateStream(
            List<String> userIds,
            AttendanceDateRange range
    ) {
        if (userIds.size() == 1) {
            return attendanceRepository.streamMonthlyByUserBetweenDates(
                    userIds.get(0),
                    range.fromDate(),
                    range.toDate()
            );
        }

        return attendanceRepository.streamMonthlyByUsersBetweenDates(
                userIds,
                range.fromDate(),
                range.toDate()
        );
    }

    private List<LocalDate> resolveFullyCoveredMonths(AttendanceDateRange range) {
        List<LocalDate> months = new ArrayList<>();
        YearMonth cursor = YearMonth.from(range.fromDate());
        YearMonth end = YearMonth.from(range.toDate());

        while (!cursor.isAfter(end)) {
            LocalDate monthStart = cursor.atDay(1);
            LocalDate monthEnd = cursor.atEndOfMonth();
            if (!range.fromDate().isAfter(monthStart) && !range.toDate().isBefore(monthEnd)) {
                months.add(monthStart);
            }
            cursor = cursor.plusMonths(1);
        }

        return months;
    }

    private Stream<AttendanceDaywiseExportRow> streamDaywiseExportRows(
            List<String> userIds,
            AttendanceDateRange range,
            Map<String, UserEntity> usersById,
            boolean includeSummaryFallbackNote
    ) {
        if (userIds == null || userIds.isEmpty()) {
            return Stream.empty();
        }

        Stream<AttendanceDaywiseExportRow> rawRows = attendanceRepository
                .streamDaywiseBetweenDatesForUsers(userIds, range.fromDate(), range.toDate())
                .map(row -> toDaywiseExportRow(row, usersById));
        if (!includeSummaryFallbackNote) {
            return rawRows;
        }
        return Stream.concat(Stream.of(buildDaywiseSummaryFallbackNoteRow()), rawRows);
    }

    private Stream<AttendanceExportRow> streamMonthwiseExportRows(
            List<ResolvedMonthwiseAttendanceRow> rows,
            Map<String, UserEntity> usersById
    ) {
        if (rows == null || rows.isEmpty()) {
            return Stream.empty();
        }

        return rows.stream()
                .map(row -> toMonthwiseExportRow(row, usersById));
    }

    private ResolvedMonthwiseAttendanceRow toResolvedMonthwiseAttendanceRow(AttendanceSummaryEntity summary) {
        return new ResolvedMonthwiseAttendanceRow(
                summary.getUserId(),
                summary.getMonth(),
                safeCount(summary.getPresentCount()),
                safeCount(summary.getAbsentCount()),
                safeCount(summary.getHalfDayCount()),
                safeCount(summary.getTotalCount())
        );
    }

    private AttendanceDaywiseExportRow toDaywiseExportRow(
            AttendanceDaywiseAggregateProjection row,
            Map<String, UserEntity> usersById
    ) {
        UserEntity user = usersById.get(row.getUserId());
        String employeeName = user != null ? user.getFullName() : row.getUserId();
        String email = user != null ? user.getEmail() : "";
        return new AttendanceDaywiseExportRow(
                row.getAttendanceDate().toString(),
                employeeName,
                email,
                row.getPresentCount(),
                row.getAbsentCount(),
                row.getHalfDayCount(),
                row.getTotalCount()
        );
    }

    private AttendanceExportRow toMonthwiseExportRow(
            ResolvedMonthwiseAttendanceRow row,
            Map<String, UserEntity> usersById
    ) {
        UserEntity user = usersById.get(row.userId());
        String employeeName = user != null ? user.getFullName() : row.userId();
        String email = user != null ? user.getEmail() : "";
        return new AttendanceExportRow(
                employeeName,
                email,
                YearMonth.from(row.monthStart()).toString(),
                row.present(),
                row.absent(),
                row.halfDay(),
                row.total()
        );
    }

    private AttendanceDaywiseExportRow buildDaywiseSummaryFallbackNoteRow() {
        return new AttendanceDaywiseExportRow(
                DAYWISE_SUMMARY_NOTE_DATE,
                DAYWISE_SUMMARY_NOTE_NAME,
                DAYWISE_SUMMARY_NOTE_EMAIL,
                0,
                0,
                0,
                0
        );
    }

    private long safeCount(Integer value) {
        return value == null ? 0 : value.longValue();
    }

    private AttendanceResponse toResponse(AttendanceEntity entity) {
        return AttendanceResponse.builder()
                .id(entity.getId())
                .userId(entity.getUserId())
                .attendanceDate(entity.getAttendanceDate())
                .clockIn(entity.getClockIn())
                .clockOut(entity.getClockOut())
                .workedHours(entity.getWorkedHours())
                .status(entity.getStatus())
                .build();
    }

    private record ResolvedMonthwiseAttendance(
            List<ResolvedMonthwiseAttendanceRow> rows,
            boolean usedSummaryFallback
    ) {

        private static ResolvedMonthwiseAttendance empty() {
            return new ResolvedMonthwiseAttendance(List.of(), false);
        }
    }

    private record ResolvedMonthwiseAttendanceRow(
            String userId,
            LocalDate monthStart,
            long present,
            long absent,
            long halfDay,
            long total
    ) {
    }

    private record UserMonthKey(
            String userId,
            LocalDate monthStart
    ) {
    }

    private record AttendanceTotals(long present, long absent, long halfDay, long total) {

        private static AttendanceTotals empty() {
            return new AttendanceTotals(0, 0, 0, 0);
        }
    }

    private record AttendanceDateRange(
            LocalDate fromDate,
            LocalDate toDate
    ) {
    }
}
