package com.hrms.master.repository;

import com.hrms.master.entity.TenantSequenceEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface TenantSequenceRepository extends JpaRepository<TenantSequenceEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select ts from TenantSequenceEntity ts where ts.tenantId = :tenantId")
    Optional<TenantSequenceEntity> findByTenantIdForUpdate(@Param("tenantId") UUID tenantId);
}
