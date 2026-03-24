package com.hrms.modules.dashboard.dto;

import com.hrms.common.enums.Role;
import com.hrms.modules.attendance.dto.AttendanceResponse;
import com.hrms.modules.leave.dto.LeaveBalanceResponse;
import lombok.Builder;

import java.util.List;

@Builder
public record DashboardResponse(
        Role role,
        Long totalEmployees,
        Long todayAttendanceCount,
        Long pendingLeaves,
        Long teamAttendance,
        Long pendingApprovals,
        List<LeaveBalanceResponse> leaveBalanceSummary,
        List<AttendanceResponse> recentAttendance
) {
}
