package com.hrms.modules.leave.repository;

import com.hrms.common.enums.AccrualType;
import com.hrms.modules.leave.entity.LeavePolicyEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeavePolicyRepository extends JpaRepository<LeavePolicyEntity, UUID> {

    Optional<LeavePolicyEntity> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<LeavePolicyEntity> findByTenantIdAndLeaveTypeId(UUID tenantId, UUID leaveTypeId);

    List<LeavePolicyEntity> findAllByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    List<LeavePolicyEntity> findAllByTenantIdAndAccrualType(UUID tenantId, AccrualType accrualType);
}
