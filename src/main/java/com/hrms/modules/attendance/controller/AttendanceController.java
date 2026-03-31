package com.hrms.modules.attendance.controller;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.modules.attendance.dto.AttendanceExportRequest;
import com.hrms.modules.attendance.dto.AttendanceReportResponse;
import com.hrms.modules.attendance.dto.AttendanceResponse;
import com.hrms.modules.attendance.service.AttendanceService;
import com.hrms.tenant.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/attendance")
@RequiredArgsConstructor
public class AttendanceController {

    private static final MediaType EXCEL_MEDIA_TYPE =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final AttendanceService attendanceService;

    @PostMapping("/clock-in")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'HR')")
    public ResponseEntity<AttendanceResponse> clockIn() {
        return ResponseEntity.ok(attendanceService.clockIn());
    }

    @PostMapping("/clock-out")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'HR')")
    public ResponseEntity<AttendanceResponse> clockOut() {
        return ResponseEntity.ok(attendanceService.clockOut());
    }

    @GetMapping("/me")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'HR', 'ADMIN')")
    public ResponseEntity<List<AttendanceResponse>> getMyAttendance(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate
    ) {
        return ResponseEntity.ok(attendanceService.getMyAttendance(fromDate, toDate));
    }

    @GetMapping("/me/today")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'HR', 'ADMIN')")
    public ResponseEntity<AttendanceResponse> getMyTodayAttendance() {
        return ResponseEntity.ok(attendanceService.getTodayAttendance());
    }

    @GetMapping("/report")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'HR', 'ADMIN')")
    public ResponseEntity<AttendanceReportResponse> getAttendanceReport(
            @RequestParam("fromDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam("toDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(value = "userId", required = false) String userId
    ) {
        return ResponseEntity.ok(attendanceService.getAttendanceReport(fromDate, toDate, userId));
    }

    @GetMapping("/me/monthly")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'HR')")
    public ResponseEntity<AttendanceReportResponse> getMyMonthlyAttendanceReport() {
        return ResponseEntity.ok(attendanceService.getMyMonthlyAttendanceReport());
    }

    @PostMapping("/export")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'HR', 'ADMIN')")
    public ResponseEntity<StreamingResponseBody> exportAttendanceReport(
            @Valid @RequestBody AttendanceExportRequest request,
            HttpServletRequest servletRequest
    ) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        Map<String, String> mdcContext = MDC.getCopyOfContextMap();
        StreamingResponseBody responseBody = outputStream -> {
            String previousTenant = TenantContext.getCurrentTenant();
            Map<String, String> previousMdc = MDC.getCopyOfContextMap();
            try {
                if (mdcContext != null) {
                    MDC.setContextMap(mdcContext);
                } else {
                    MDC.clear();
                    MDC.put("path", servletRequest.getRequestURI());
                    MDC.put("method", servletRequest.getMethod());
                }
                if (actor.databaseName() != null && !actor.databaseName().isBlank()) {
                    TenantContext.setCurrentTenant(actor.databaseName());
                    MDC.put("tenant", actor.databaseName());
                }
                MDC.put("user", actor.userId() != null ? actor.userId() : actor.email());
                attendanceService.exportAttendanceReport(actor, request, outputStream);
            } finally {
                if (previousTenant != null && !previousTenant.isBlank()) {
                    TenantContext.setCurrentTenant(previousTenant);
                } else {
                    TenantContext.clear();
                }
                if (previousMdc != null) {
                    MDC.setContextMap(previousMdc);
                } else {
                    MDC.clear();
                }
            }
        };
        return ResponseEntity.ok()
                .contentType(EXCEL_MEDIA_TYPE)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=attendance-report.xlsx")
                .body(responseBody);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('HR', 'ADMIN')")
    public ResponseEntity<List<AttendanceResponse>> getAttendance(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String userId
    ) {
        return ResponseEntity.ok(attendanceService.getAttendance(date, userId));
    }
}
