package com.hrms.modules.leave.repository;

import com.hrms.common.enums.LeaveStatus;
import com.hrms.modules.leave.entity.LeaveRequestEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequestEntity, UUID> {

    List<LeaveRequestEntity> findAllByUserId(String userId);

    List<LeaveRequestEntity> findAllByAssignedToUserId(String assignedToUserId);

    long countByStatus(LeaveStatus status);

    long countByStatusAndAssignedToUserId(LeaveStatus status, String assignedToUserId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select lr from LeaveRequestEntity lr where lr.id = :id")
    Optional<LeaveRequestEntity> findByIdForUpdate(@Param("id") UUID id);
}
