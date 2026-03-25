package com.hrms.modules.leave.controller;

import com.hrms.modules.leave.dto.CreateLeavePolicyRequest;
import com.hrms.modules.leave.dto.LeavePolicyResponse;
import com.hrms.modules.leave.dto.UpdateLeavePolicyRequest;
import com.hrms.modules.leave.service.LeavePolicyService;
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
@RequestMapping("/leave-policies")
@RequiredArgsConstructor
public class LeavePolicyController {

    private final LeavePolicyService leavePolicyService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<LeavePolicyResponse> createLeavePolicy(@Valid @RequestBody CreateLeavePolicyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(leavePolicyService.createLeavePolicy(request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'HR')")
    public ResponseEntity<List<LeavePolicyResponse>> getLeavePolicies() {
        return ResponseEntity.ok(leavePolicyService.getLeavePolicies());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<LeavePolicyResponse> updateLeavePolicy(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateLeavePolicyRequest request
    ) {
        return ResponseEntity.ok(leavePolicyService.updateLeavePolicy(id, request));
    }
}
