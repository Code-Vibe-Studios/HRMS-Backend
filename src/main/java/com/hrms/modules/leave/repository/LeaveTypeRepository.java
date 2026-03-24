package com.hrms.modules.leave.repository;

import com.hrms.modules.leave.entity.LeaveTypeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeaveTypeRepository extends JpaRepository<LeaveTypeEntity, UUID> {

    List<LeaveTypeEntity> findAllByOrderByNameAsc();

    List<LeaveTypeEntity> findAllByIsActiveTrueOrderByNameAsc();

    Optional<LeaveTypeEntity> findByIdAndIsActiveTrue(UUID id);

    @Query("select lt from LeaveTypeEntity lt where lower(lt.name) = lower(:name)")
    Optional<LeaveTypeEntity> findByNameIgnoreCase(@Param("name") String name);

    @Query("select lt from LeaveTypeEntity lt where lower(lt.name) = lower(:name) and lt.id <> :id")
    Optional<LeaveTypeEntity> findByNameIgnoreCaseAndIdNot(@Param("name") String name, @Param("id") UUID id);
}
