package com.hrms.modules.leave.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.modules.leave.dto.CreateLeaveTypeRequest;
import com.hrms.modules.leave.dto.LeaveTypeResponse;
import com.hrms.modules.leave.dto.UpdateLeaveTypeRequest;
import com.hrms.modules.leave.entity.LeaveTypeEntity;
import com.hrms.modules.leave.repository.LeaveTypeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LeaveTypeService {

    private final LeaveTypeRepository leaveTypeRepository;
    private final LeaveBalanceProvisioningService leaveBalanceProvisioningService;

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public List<LeaveTypeResponse> getLeaveTypes() {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        ensureTenantUser(actor);
        List<LeaveTypeEntity> leaveTypes = actor.role() == Role.ADMIN
                ? leaveTypeRepository.findAllByOrderByNameAsc()
                : leaveTypeRepository.findAllByIsActiveTrueOrderByNameAsc();

        return leaveTypes
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(transactionManager = "tenantTransactionManager")
    public LeaveTypeResponse createLeaveType(CreateLeaveTypeRequest request) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        ensureTenantUser(actor);
        ensureRole(actor, Role.ADMIN);

        String leaveTypeName = request.name().trim();
        leaveTypeRepository.findByNameIgnoreCase(leaveTypeName)
                .ifPresent(existing -> {
                    throw new ApiException(HttpStatus.CONFLICT, "Leave type already exists");
                });

        LeaveTypeEntity leaveType;
        try {
            leaveType = leaveTypeRepository.save(LeaveTypeEntity.builder()
                    .id(UUID.randomUUID())
                    .name(leaveTypeName)
                    .annualLimit(request.annualLimit())
                    .isActive(request.isActive() == null || request.isActive())
                    .build());
        } catch (DataIntegrityViolationException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "Leave type already exists");
        }

        // Provision balance rows for all existing users on creation.
        // Unique constraint prevents duplicates if the same provisioning runs again.
        leaveBalanceProvisioningService.provisionBalancesForExistingUsers(actor.tenantId(), leaveType);
        return toResponse(leaveType);
    }

    @Transactional(transactionManager = "tenantTransactionManager")
    public LeaveTypeResponse updateLeaveType(UUID leaveTypeId, UpdateLeaveTypeRequest request) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        ensureTenantUser(actor);
        ensureRole(actor, Role.ADMIN);

        if (request.name() == null && request.annualLimit() == null && request.isActive() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "At least one field is required for update");
        }

        LeaveTypeEntity existing = leaveTypeRepository.findById(leaveTypeId)
                .orElseThrow(() -> new ResourceNotFoundException("Leave type not found"));

        boolean wasActive = existing.isActive();

        if (request.name() != null) {
            String updatedName = request.name().trim();
            if (updatedName.isEmpty()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Leave type name cannot be blank");
            }

            leaveTypeRepository.findByNameIgnoreCaseAndIdNot(updatedName, existing.getId())
                    .ifPresent(duplicate -> {
                        throw new ApiException(HttpStatus.CONFLICT, "Leave type already exists");
                    });

            existing.setName(updatedName);
        }

        if (request.annualLimit() != null) {
            existing.setAnnualLimit(request.annualLimit());
        }

        if (request.isActive() != null) {
            existing.setActive(request.isActive());
        }

        LeaveTypeEntity saved;
        try {
            saved = leaveTypeRepository.save(existing);
        } catch (DataIntegrityViolationException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "Leave type already exists");
        }
        if (!wasActive && saved.isActive()) {
            leaveBalanceProvisioningService.provisionBalancesForExistingUsers(actor.tenantId(), saved);
        }
        return toResponse(saved);
    }

    private void ensureTenantUser(AuthenticatedUser actor) {
        if (actor.tenantId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Operation is only allowed for tenant users");
        }
    }

    private void ensureRole(AuthenticatedUser actor, Role expectedRole) {
        if (actor.role() != expectedRole) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Insufficient permission");
        }
    }

    private LeaveTypeResponse toResponse(LeaveTypeEntity entity) {
        return LeaveTypeResponse.builder()
                .id(entity.getId())
                .name(entity.getName())
                .annualLimit(entity.getAnnualLimit())
                .isActive(entity.isActive())
                .build();
    }
}
