package com.hrms.modules.leave.controller;

import com.hrms.modules.leave.dto.LeaveBalanceActionResponse;
import com.hrms.modules.leave.service.LeaveBalanceAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class LeaveBalanceAdminController {

    private final LeaveBalanceAdminService leaveBalanceAdminService;

    @PostMapping("/recalculate-leave-balances")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<LeaveBalanceActionResponse> recalculateLeaveBalances() {
        return ResponseEntity.ok(leaveBalanceAdminService.recalculateLeaveBalances());
    }

    @PostMapping("/fix-leave-balances")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    public ResponseEntity<LeaveBalanceActionResponse> fixLeaveBalances() {
        return ResponseEntity.ok(leaveBalanceAdminService.fixLeaveBalances());
    }
}
