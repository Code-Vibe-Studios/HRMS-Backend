package com.hrms.master.repository;

import com.hrms.master.entity.TenantEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TenantRepository extends JpaRepository<TenantEntity, UUID> {

    Optional<TenantEntity> findByDatabaseName(String databaseName);

    boolean existsByDatabaseName(String databaseName);

    Optional<TenantEntity> findByTenantCode(String tenantCode);

    boolean existsByTenantCode(String tenantCode);
}
