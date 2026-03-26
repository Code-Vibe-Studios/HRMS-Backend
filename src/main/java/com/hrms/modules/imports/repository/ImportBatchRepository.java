package com.hrms.modules.imports.repository;

import com.hrms.modules.imports.entity.ImportBatchEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ImportBatchRepository extends JpaRepository<ImportBatchEntity, UUID> {

    Optional<ImportBatchEntity> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<ImportBatchEntity> findByTenantIdAndFileChecksum(UUID tenantId, String fileChecksum);
}
