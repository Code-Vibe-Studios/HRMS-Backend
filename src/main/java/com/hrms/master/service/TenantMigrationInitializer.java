package com.hrms.master.service;

import com.hrms.master.entity.TenantEntity;
import com.hrms.master.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class TenantMigrationInitializer implements ApplicationRunner {

    private final TenantRepository tenantRepository;
    private final TenantFlywayMigrationService tenantFlywayMigrationService;

    @Override
    public void run(ApplicationArguments args) {
        List<TenantEntity> tenants = tenantRepository.findAll();

        for (TenantEntity tenant : tenants) {
            tenantFlywayMigrationService.migrateTenantDatabase(tenant.getDatabaseName());
        }

        log.info("Tenant migration check completed for {} tenant databases", tenants.size());
    }
}
