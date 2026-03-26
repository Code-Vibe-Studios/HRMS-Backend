package com.hrms.modules.imports.repository;

import com.hrms.modules.imports.entity.ImportBatchErrorEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ImportBatchErrorRepository extends JpaRepository<ImportBatchErrorEntity, UUID> {

    List<ImportBatchErrorEntity> findAllByBatchIdOrderByRowNumberAscCreatedAtAsc(UUID batchId);

    void deleteAllByBatchId(UUID batchId);
}
