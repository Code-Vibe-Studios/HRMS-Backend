package com.hrms.modules.leave.controller;

import com.hrms.modules.leave.dto.LeaveLedgerResponse;
import com.hrms.modules.leave.service.LeaveLedgerService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/leave-ledger")
@RequiredArgsConstructor
public class LeaveLedgerController {

    private final LeaveLedgerService leaveLedgerService;

    @GetMapping("/me")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'HR', 'ADMIN')")
    public ResponseEntity<Page<LeaveLedgerResponse>> getMyLedger(
            @RequestParam("month") String month,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(leaveLedgerService.getMyLedger(month, page, size));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'HR', 'ADMIN')")
    public ResponseEntity<Page<LeaveLedgerResponse>> getLedger(
            @RequestParam("month") String month,
            @RequestParam(value = "userId", required = false) String userId,
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(leaveLedgerService.getLedger(month, userId, search, page, size));
    }
}
