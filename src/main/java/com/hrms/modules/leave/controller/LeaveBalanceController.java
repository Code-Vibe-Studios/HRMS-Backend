package com.hrms.modules.leave.controller;

import com.hrms.modules.leave.dto.LeaveBalanceOverrideRequest;
import com.hrms.modules.leave.dto.LeaveBalanceResponse;
import com.hrms.modules.leave.service.LeaveBalanceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/leave-balance")
@RequiredArgsConstructor
public class LeaveBalanceController {

    private final LeaveBalanceService leaveBalanceService;

    @GetMapping("/me")
    @PreAuthorize("hasAnyRole('HR', 'EMPLOYEE')")
    public ResponseEntity<List<LeaveBalanceResponse>> getMyBalance() {
        return ResponseEntity.ok(leaveBalanceService.getMyBalance());
    }

    @PutMapping("/{userId}")
    @PreAuthorize("hasRole('HR')")
    public ResponseEntity<LeaveBalanceResponse> overrideBalance(
            @PathVariable String userId,
            @Valid @RequestBody LeaveBalanceOverrideRequest request
    ) {
        return ResponseEntity.ok(leaveBalanceService.overrideBalance(userId, request));
    }
}
