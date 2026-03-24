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
import com.hrms.modules.leave.entity.LeaveBalanceEntity;
import com.hrms.modules.leave.entity.LeaveTypeEntity;
import com.hrms.modules.leave.repository.LeaveBalanceRepository;
import com.hrms.modules.leave.repository.LeaveRequestRepository;
import com.hrms.modules.leave.repository.LeaveTypeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private final UserRepository userRepository;
    private final AttendanceRepository attendanceRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final LeaveTypeRepository leaveTypeRepository;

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
        LocalDate today = LocalDate.now();
        long todayAttendanceCount = attendanceRepository.countByDate(today);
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

        LocalDate today = LocalDate.now();
        long teamAttendance = employeeIds.isEmpty()
                ? 0
                : attendanceRepository.countByDateAndUserIdIn(today, employeeIds);

        long pendingApprovals = leaveRequestRepository.countByStatusAndAssignedToUserId(LeaveStatus.PENDING, actor.userId());

        return DashboardResponse.builder()
                .role(actor.role())
                .teamAttendance(teamAttendance)
                .pendingApprovals(pendingApprovals)
                .build();
    }

    private DashboardResponse getEmployeeDashboard(AuthenticatedUser actor) {
        List<LeaveBalanceEntity> balances = leaveBalanceRepository.findAllByUserIdOrderByCreatedAtDesc(actor.userId());
        Map<UUID, String> leaveTypeNames = leaveTypeRepository.findAllByOrderByNameAsc()
                .stream()
                .collect(Collectors.toMap(LeaveTypeEntity::getId, LeaveTypeEntity::getName, (left, right) -> left));

        List<LeaveBalanceResponse> balanceSummary = balances.stream()
                .map(balance -> LeaveBalanceResponse.builder()
                        .leaveTypeId(balance.getLeaveTypeId())
                        .leaveTypeName(leaveTypeNames.getOrDefault(balance.getLeaveTypeId(), "UNKNOWN"))
                        .total(balance.getTotal())
                        .used(balance.getUsed())
                        .remaining(balance.getRemaining())
                        .build())
                .toList();

        List<AttendanceResponse> recentAttendance = attendanceRepository.findTop7ByUserIdOrderByDateDescCreatedAtDesc(actor.userId())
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
                .date(entity.getDate())
                .clockInTime(entity.getClockInTime())
                .clockOutTime(entity.getClockOutTime())
                .workedHours(entity.getWorkedHours())
                .status(entity.getStatus())
                .build();
    }
}
