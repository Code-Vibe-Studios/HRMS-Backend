package com.hrms.modules.leave.repository;

import com.hrms.modules.leave.entity.LeaveRequestEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequestEntity, UUID> {

    List<LeaveRequestEntity> findAllByUserId(String userId);

    List<LeaveRequestEntity> findAllByAssignedToUserId(String assignedToUserId);
}
