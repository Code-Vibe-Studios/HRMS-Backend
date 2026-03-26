package com.hrms.modules.attendance.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.AttendanceStatus;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.master.repository.UserRepository;
import com.hrms.modules.attendance.dto.AttendanceReportResponse;
import com.hrms.modules.attendance.dto.AttendanceResponse;
import com.hrms.modules.attendance.entity.AttendanceEntity;
import com.hrms.modules.attendance.repository.AttendanceRepository;
import com.hrms.modules.attendance.repository.projection.AttendanceStatusCountProjection;
import lombok.RequiredArgsConstructor;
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
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AttendanceService {

    private static final BigDecimal FULL_DAY_THRESHOLD_HOURS = BigDecimal.valueOf(8);
    private static final Clock UTC_CLOCK = Clock.systemUTC();
    private static final Set<Role> TEAM_ATTENDANCE_ROLES = Set.of(Role.EMPLOYEE, Role.HR);

    private final AttendanceRepository attendanceRepository;
    private final UserRepository userRepository;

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

    public AttendanceReportResponse getAttendanceReport(LocalDate fromDate, LocalDate toDate) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        ensureTenantUser(actor);

        DateRange dateRange = resolveReportDateRange(fromDate, toDate);
        if (actor.role() == Role.EMPLOYEE) {
            return buildEmployeeReport(actor.userId(), dateRange.fromDate(), dateRange.toDate());
        }

        if (actor.role() != Role.HR && actor.role() != Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only EMPLOYEE, HR and ADMIN can access attendance analytics");
        }

        return buildTeamReport(actor, dateRange.fromDate(), dateRange.toDate());
    }

    public AttendanceReportResponse getMyMonthlyAttendanceReport() {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        ensureTenantUser(actor);

        LocalDate now = today();
        LocalDate start = now.withDayOfMonth(1);
        LocalDate end = now;

        return buildEmployeeReport(actor.userId(), start, end);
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

    private long[] extractPresentAndHalfDayCounts(List<AttendanceStatusCountProjection> rows) {
        long present = 0;
        long halfDay = 0;

        for (AttendanceStatusCountProjection row : rows) {
            if (row == null || row.getStatus() == null) {
                continue;
            }

            AttendanceStatus status = row.getStatus();
            long count = row.getCount();

            if (status == AttendanceStatus.PRESENT) {
                present += count;
            } else if (status == AttendanceStatus.HALF_DAY) {
                halfDay += count;
            }
        }

        return new long[]{present, halfDay};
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

    private AttendanceReportResponse buildEmployeeReport(String userId, LocalDate fromDate, LocalDate toDate) {
        List<AttendanceStatusCountProjection> aggregatedRows =
                attendanceRepository.countByStatusBetweenDatesForUser(userId, fromDate, toDate);
        long[] counts = extractPresentAndHalfDayCounts(aggregatedRows);
        long present = counts[0];
        long halfDay = counts[1];
        long total = calculateDayCount(fromDate, toDate);
        long absent = Math.max(0, total - present - halfDay);

        return AttendanceReportResponse.builder()
                .present(present)
                .halfDay(halfDay)
                .absent(absent)
                .total(total)
                .build();
    }

    private AttendanceReportResponse buildTeamReport(AuthenticatedUser actor, LocalDate fromDate, LocalDate toDate) {
        long teamMemberCount = userRepository.countByTenantIdAndRoleIn(actor.tenantId(), TEAM_ATTENDANCE_ROLES);
        if (teamMemberCount <= 0) {
            return AttendanceReportResponse.builder()
                    .present(0)
                    .halfDay(0)
                    .absent(0)
                    .total(0)
                    .build();
        }

        List<AttendanceStatusCountProjection> aggregatedRows = attendanceRepository.countByStatusBetweenDates(fromDate, toDate);
        long[] counts = extractPresentAndHalfDayCounts(aggregatedRows);
        long present = counts[0];
        long halfDay = counts[1];
        long total = teamMemberCount * calculateDayCount(fromDate, toDate);
        long absent = Math.max(0, total - present - halfDay);

        return AttendanceReportResponse.builder()
                .present(present)
                .halfDay(halfDay)
                .absent(absent)
                .total(total)
                .build();
    }

    private DateRange resolveReportDateRange(LocalDate fromDate, LocalDate toDate) {
        if (fromDate == null && toDate == null) {
            LocalDate today = today();
            return new DateRange(today, today);
        }

        LocalDate effectiveFrom = fromDate != null ? fromDate : toDate;
        LocalDate effectiveTo = toDate != null ? toDate : fromDate;
        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "from cannot be after to");
        }

        return new DateRange(effectiveFrom, effectiveTo);
    }

    private long calculateDayCount(LocalDate fromDate, LocalDate toDate) {
        return ChronoUnit.DAYS.between(fromDate, toDate) + 1;
    }

    private record DateRange(LocalDate fromDate, LocalDate toDate) {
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
}
