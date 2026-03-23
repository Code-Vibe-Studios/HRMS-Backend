package com.hrms.modules.leave.controller;

import com.hrms.modules.leave.dto.CreateLeaveRequest;
import com.hrms.modules.leave.dto.LeaveResponse;
import com.hrms.modules.leave.dto.LeaveStatusUpdateRequest;
import com.hrms.modules.leave.service.LeaveService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/leaves")
@RequiredArgsConstructor
public class LeaveController {

    private final LeaveService leaveService;

    @PostMapping
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'HR')")
    public ResponseEntity<LeaveResponse> applyLeave(@Valid @RequestBody CreateLeaveRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(leaveService.applyLeave(request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'HR', 'EMPLOYEE')")
    public ResponseEntity<List<LeaveResponse>> getLeaves() {
        return ResponseEntity.ok(leaveService.getLeaves());
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'HR')")
    public ResponseEntity<LeaveResponse> updateLeaveStatus(
            @PathVariable UUID id,
            @Valid @RequestBody LeaveStatusUpdateRequest request
    ) {
        return ResponseEntity.ok(leaveService.updateStatus(id, request));
    }
}
