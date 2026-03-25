package com.hrms.modules.leave.service;

import com.hrms.common.enums.LeaveStatus;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.modules.leave.entity.LeaveRequestEntity;
import com.hrms.modules.leave.repository.LeaveRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LeaveApprovalTransactionService {

    private final LeaveRequestRepository leaveRequestRepository;
    private final LeavePolicyService leavePolicyService;

    @Transactional(transactionManager = "tenantTransactionManager")
    public LeaveRequestEntity updateStatusWithLock(
            UUID leaveId,
            String approverUserId,
            Role approverRole,
            UUID tenantId,
            Role applicantRole,
            LeaveStatus targetStatus
    ) {
        LeaveRequestEntity leaveRequest = leaveRequestRepository.findByIdForUpdate(leaveId)
                .orElseThrow(() -> new ResourceNotFoundException("Leave request not found"));

        if (!approverUserId.equals(leaveRequest.getAssignedToUserId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the assigned leader can update leave status");
        }

        if (leaveRequest.getStatus() != LeaveStatus.PENDING) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only pending leave requests can be updated");
        }

        validateApprovalHierarchy(applicantRole, approverRole);

        if (targetStatus == LeaveStatus.APPROVED) {
            boolean lop = leavePolicyService.consumeApprovedLeaveInCurrentTransaction(
                    leaveRequest.getUserId(),
                    leaveRequest.getLeaveTypeId(),
                    leaveRequest.getDaysRequested(),
                    tenantId,
                    leaveId.toString()
            );
            leaveRequest.setLop(lop);
        }

        leaveRequest.setStatus(targetStatus);
        return leaveRequestRepository.save(leaveRequest);
    }

    private void validateApprovalHierarchy(Role applicantRole, Role approverRole) {
        if (applicantRole == Role.EMPLOYEE && approverRole == Role.HR) {
            return;
        }

        if (applicantRole == Role.HR && approverRole == Role.ADMIN) {
            return;
        }

        throw new ApiException(
                HttpStatus.FORBIDDEN,
                "Invalid approval hierarchy. HR approves EMPLOYEE leaves, ADMIN approves HR leaves"
        );
    }
}
