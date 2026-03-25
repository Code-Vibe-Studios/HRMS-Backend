package com.hrms.modules.leave.service;

public record LeaveBalanceRepairResult(
        int createdCount,
        int updatedCount
) {
    public static LeaveBalanceRepairResult empty() {
        return new LeaveBalanceRepairResult(0, 0);
    }

    public LeaveBalanceRepairResult plus(LeaveBalanceRepairResult other) {
        return new LeaveBalanceRepairResult(
                createdCount + other.createdCount,
                updatedCount + other.updatedCount
        );
    }
}
