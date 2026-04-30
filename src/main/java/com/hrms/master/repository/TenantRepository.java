package com.hrms.master.repository;

import com.hrms.master.entity.TenantEntity;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenantRepository extends JpaRepository<TenantEntity, UUID> {

    Optional<TenantEntity> findByDatabaseName(String databaseName);

    boolean existsByDatabaseName(String databaseName);

    Optional<TenantEntity> findByTenantCode(String tenantCode);

    boolean existsByTenantCode(String tenantCode);

    @Query(value = """
            SELECT t.id AS tenantId,
                   t.name AS tenantName,
                   t.tenant_code AS tenantCode,
                   t.status AS tenantStatus,
                   t.tenant_logo_url AS tenantLogoUrl,
                   COUNT(u.id) AS totalUsers,
                   SUM(CASE WHEN u.role = 'ADMIN' THEN 1 ELSE 0 END) AS adminCount,
                   SUM(CASE WHEN u.role = 'HR' THEN 1 ELSE 0 END) AS hrCount,
                   SUM(CASE WHEN u.role = 'EMPLOYEE' THEN 1 ELSE 0 END) AS employeeCount
            FROM tenants t
            LEFT JOIN users u ON u.tenant_id = t.id AND u.is_deleted = FALSE
            GROUP BY t.id, t.name, t.tenant_code, t.status, t.tenant_logo_url
            ORDER BY t.created_at DESC
            """, nativeQuery = true)
    List<TenantAnalyticsProjection> fetchTenantAnalytics();

    interface TenantAnalyticsProjection {
        String getTenantId();

        String getTenantName();

        String getTenantCode();

        String getTenantStatus();

        String getTenantLogoUrl();

        Long getTotalUsers();

        Long getAdminCount();

        Long getHrCount();

        Long getEmployeeCount();
    }
}
