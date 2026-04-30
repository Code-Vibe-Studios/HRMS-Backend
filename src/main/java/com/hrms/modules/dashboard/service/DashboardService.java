package com.hrms.modules.dashboard.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.LeaveStatus;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.master.repository.UserRepository;
import com.hrms.modules.attendance.dto.AttendanceResponse;
import com.hrms.modules.attendance.entity.AttendanceEntity;
import com.hrms.modules.attendance.repository.AttendanceRepository;
import com.hrms.modules.dashboard.dto.DashboardResponse;
import com.hrms.modules.leave.dto.LeaveBalanceResponse;
import com.hrms.modules.leave.repository.LeaveRequestRepository;
import com.hrms.modules.leave.service.LeaveBalanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    private final UserRepository userRepository;
    private final AttendanceRepository attendanceRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final LeaveBalanceService leaveBalanceService;

    public DashboardResponse getDashboard() {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        ensureTenantUser(actor);

        if (actor.role() == Role.ADMIN) {
            return getAdminDashboard(actor);
        }

        if (actor.role() == Role.HR) {
            return getHrDashboard(actor);
        }

        if (actor.role() == Role.EMPLOYEE) {
            return getEmployeeDashboard(actor);
        }

        throw new ApiException(HttpStatus.FORBIDDEN, "SUPER_ADMIN cannot access tenant dashboard");
    }

    private DashboardResponse getAdminDashboard(AuthenticatedUser actor) {
        long totalEmployees = userRepository.countByTenantIdAndRoleNot(actor.tenantId(), Role.SUPER_ADMIN);
        LocalDate today = today();
        long todayAttendanceCount = attendanceRepository.countByAttendanceDate(today);
        long pendingLeaves = leaveRequestRepository.countByStatusAndAssignedToUserId(LeaveStatus.PENDING, actor.userId());

        return DashboardResponse.builder()
                .role(actor.role())
                .totalEmployees(totalEmployees)
                .todayAttendanceCount(todayAttendanceCount)
                .pendingLeaves(pendingLeaves)
                .build();
    }

    private DashboardResponse getHrDashboard(AuthenticatedUser actor) {
        List<String> employeeIds = userRepository.findAllByTenantIdAndRole(actor.tenantId(), Role.EMPLOYEE)
                .stream()
                .map(user -> user.getId())
                .toList();

        LocalDate today = today();
        long teamAttendance = employeeIds.isEmpty()
                ? 0
                : attendanceRepository.countByAttendanceDateAndUserIdIn(today, employeeIds);

        long pendingApprovals = leaveRequestRepository.countByStatusAndAssignedToUserId(LeaveStatus.PENDING, actor.userId());

        return DashboardResponse.builder()
                .role(actor.role())
                .teamAttendance(teamAttendance)
                .pendingApprovals(pendingApprovals)
                .build();
    }

    private DashboardResponse getEmployeeDashboard(AuthenticatedUser actor) {
        List<LeaveBalanceResponse> balanceSummary = leaveBalanceService.getMyBalance();

        List<AttendanceResponse> recentAttendance = attendanceRepository.findTop7ByUserIdOrderByAttendanceDateDescCreatedAtDesc(actor.userId())
                .stream()
                .map(this::toAttendanceResponse)
                .toList();

        return DashboardResponse.builder()
                .role(actor.role())
                .leaveBalanceSummary(balanceSummary)
                .recentAttendance(recentAttendance)
                .build();
    }

    private void ensureTenantUser(AuthenticatedUser actor) {
        if (actor.tenantId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Operation is only allowed for tenant users");
        }
    }

    private AttendanceResponse toAttendanceResponse(AttendanceEntity entity) {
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

    private LocalDate today() {
        return ZonedDateTime.now(IST_ZONE).toLocalDate();
    }
}
