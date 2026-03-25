package com.hrms.modules.leave.repository;

import com.hrms.modules.leave.entity.LeaveBalanceEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeaveBalanceRepository extends JpaRepository<LeaveBalanceEntity, UUID> {

    List<LeaveBalanceEntity> findAllByUserIdOrderByCreatedAtDesc(String userId);

    List<LeaveBalanceEntity> findAllByUserIdIn(List<String> userIds);

    List<LeaveBalanceEntity> findAllByUserIdInAndLeaveTypeIdIn(List<String> userIds, List<UUID> leaveTypeIds);

    List<LeaveBalanceEntity> findAllByLeaveTypeId(UUID leaveTypeId);

    @Query("select lb.leaveTypeId from LeaveBalanceEntity lb where lb.userId = :userId")
    List<UUID> findLeaveTypeIdsByUserId(@Param("userId") String userId);

    boolean existsByUserIdAndLeaveTypeId(String userId, UUID leaveTypeId);

    Optional<LeaveBalanceEntity> findByUserIdAndLeaveTypeId(String userId, UUID leaveTypeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select lb from LeaveBalanceEntity lb where lb.userId = :userId and lb.leaveTypeId = :leaveTypeId")
    Optional<LeaveBalanceEntity> findByUserIdAndLeaveTypeIdForUpdate(
            @Param("userId") String userId,
            @Param("leaveTypeId") UUID leaveTypeId
    );
}
