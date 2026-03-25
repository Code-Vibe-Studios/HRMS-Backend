package com.hrms.modules.leave.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.LeaveStatus;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.master.entity.UserEntity;
import com.hrms.modules.leave.dto.CreateLeaveRequest;
import com.hrms.modules.leave.dto.LeaveResponse;
import com.hrms.modules.leave.dto.LeaveStatusUpdateRequest;
import com.hrms.modules.leave.entity.LeaveRequestEntity;
import com.hrms.modules.leave.repository.LeaveRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LeaveService {

    private final LeaveRequestRepository leaveRequestRepository;
    private final TenantUserLookupService tenantUserLookupService;
    private final LeaveBalanceService leaveBalanceService;
    private final LeavePolicyService leavePolicyService;
    private final LeaveApprovalTransactionService leaveApprovalTransactionService;

    // Intentionally not wrapping this method in tenantTransactionManager:
    // the flow performs master-DB role lookup + tenant-DB write, and nesting different
    // transaction managers in one method causes IllegalTransactionStateException.
    public LeaveResponse applyLeave(CreateLeaveRequest request) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        UUID tenantId = requireTenant(actor);

        if (actor.role() != Role.EMPLOYEE && actor.role() != Role.HR) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only EMPLOYEE and HR users can apply leave");
        }

        if (request.fromDate().isAfter(request.toDate())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "From date cannot be after to date");
        }

        int daysRequested = calculateDaysRequested(request);
        UUID leaveTypeId = leaveBalanceService.resolveLeaveTypeId(request.leaveTypeId());
        UserEntity applicant = tenantUserLookupService.getTenantUser(actor.userId(), tenantId);
        boolean lop = leavePolicyService.validateLeaveRequest(applicant, leaveTypeId, daysRequested);

        if (actor.userId().equals(request.assignedToUserId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Leave request cannot be assigned to self");
        }

        UserEntity assignedLeader = tenantUserLookupService.getTenantUser(request.assignedToUserId(), tenantId);
        validateAssignmentHierarchy(actor.role(), assignedLeader.getRole());

        LeaveRequestEntity leaveRequest = leaveRequestRepository.save(LeaveRequestEntity.builder()
                .id(UUID.randomUUID())
                .userId(actor.userId())
                .assignedToUserId(request.assignedToUserId())
                .leaveTypeId(leaveTypeId)
                .fromDate(request.fromDate())
                .toDate(request.toDate())
                .daysRequested(daysRequested)
                .lop(lop)
                .status(LeaveStatus.PENDING)
                .build());

        return toResponse(leaveRequest);
    }

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public List<LeaveResponse> getLeaves() {
        AuthenticatedUser actor = SecurityUtils.currentUser();

        List<LeaveRequestEntity> leaveRequests;
        if (actor.role() == Role.EMPLOYEE) {
            leaveRequests = leaveRequestRepository.findAllByUserId(actor.userId());
        } else if (actor.role() == Role.HR) {
            leaveRequests = mergeOwnAndAssigned(actor.userId());
        } else if (actor.role() == Role.ADMIN) {
            leaveRequests = leaveRequestRepository.findAllByAssignedToUserId(actor.userId());
        } else {
            throw new ApiException(HttpStatus.FORBIDDEN, "SUPER_ADMIN cannot access tenant leave data");
        }

        return leaveRequests.stream().map(this::toResponse).toList();
    }

    // Intentionally non-transactional at service level for the same cross-manager reason.
    public LeaveResponse updateStatus(UUID leaveId, LeaveStatusUpdateRequest request) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        UUID tenantId = requireTenant(actor);

        if (actor.role() != Role.ADMIN && actor.role() != Role.HR) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only ADMIN/HR can update leave status");
        }

        if (request.status() == LeaveStatus.PENDING) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Leave status can only be APPROVED or REJECTED");
        }

        LeaveRequestEntity leaveRequest = leaveRequestRepository.findById(leaveId)
                .orElseThrow(() -> new ResourceNotFoundException("Leave request not found"));

        // Strict isolation: only the assigned leader can approve/reject this leave request.
        if (!actor.userId().equals(leaveRequest.getAssignedToUserId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the assigned leader can update leave status");
        }

        UserEntity applicant = tenantUserLookupService.getTenantUser(leaveRequest.getUserId(), tenantId);

        LeaveRequestEntity updated = leaveApprovalTransactionService.updateStatusWithLock(
                leaveId,
                actor.userId(),
                actor.role(),
                tenantId,
                applicant.getRole(),
                request.status()
        );
        return toResponse(updated);
    }

    private List<LeaveRequestEntity> mergeOwnAndAssigned(String userId) {
        List<LeaveRequestEntity> ownLeaves = leaveRequestRepository.findAllByUserId(userId);
        List<LeaveRequestEntity> assignedLeaves = leaveRequestRepository.findAllByAssignedToUserId(userId);

        Map<UUID, LeaveRequestEntity> unique = new LinkedHashMap<>();
        ownLeaves.forEach(leave -> unique.put(leave.getId(), leave));
        assignedLeaves.forEach(leave -> unique.put(leave.getId(), leave));

        return new ArrayList<>(unique.values());
    }

    private UUID requireTenant(AuthenticatedUser actor) {
        if (actor.tenantId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Operation is only allowed for tenant users");
        }
        return actor.tenantId();
    }

    private int calculateDaysRequested(CreateLeaveRequest request) {
        long days = ChronoUnit.DAYS.between(request.fromDate(), request.toDate()) + 1;
        if (days <= 0 || days > Integer.MAX_VALUE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid leave duration");
        }
        return (int) days;
    }

    private void validateAssignmentHierarchy(Role requesterRole, Role assignedLeaderRole) {
        if (requesterRole == Role.EMPLOYEE && assignedLeaderRole == Role.HR) {
            return;
        }

        if (requesterRole == Role.HR && assignedLeaderRole == Role.ADMIN) {
            return;
        }

        throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "Invalid leader assignment. EMPLOYEE can assign only to HR, HR can assign only to ADMIN"
        );
    }

    private LeaveResponse toResponse(LeaveRequestEntity leaveRequest) {
        return LeaveResponse.builder()
                .id(leaveRequest.getId())
                .userId(leaveRequest.getUserId())
                .assignedToUserId(leaveRequest.getAssignedToUserId())
                .leaveTypeId(leaveRequest.getLeaveTypeId())
                .fromDate(leaveRequest.getFromDate())
                .toDate(leaveRequest.getToDate())
                .daysRequested(leaveRequest.getDaysRequested())
                .lop(leaveRequest.isLop())
                .status(leaveRequest.getStatus())
                .build();
    }
}
