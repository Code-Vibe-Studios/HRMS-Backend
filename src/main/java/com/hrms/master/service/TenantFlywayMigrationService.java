package com.hrms.master.service;

import com.hrms.common.exception.ApiException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.exception.FlywayValidateException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class TenantFlywayMigrationService {

    private static final Pattern MYSQL_JDBC_URL = Pattern.compile("^(jdbc:mysql://[^/]+/)([^?]+)(\\?.*)?$");

    private final DataSourceProperties dataSourceProperties;

    @Value("${app.multitenancy.master-catalog}")
    private String masterCatalog;

    public void migrateTenantDatabase(String databaseName) {
        if (databaseName == null || databaseName.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tenant database name is missing");
        }

        String tenantJdbcUrl = buildTenantJdbcUrl(databaseName);

        Flyway flyway = Flyway.configure()
                .dataSource(
                        tenantJdbcUrl,
                        dataSourceProperties.determineUsername(),
                        dataSourceProperties.determinePassword())
                .baselineOnMigrate(true)
                .locations("classpath:db/migration/tenant")
                .placeholders(Map.of("master_catalog", masterCatalog))
                .load();

        try {
            flyway.migrate();
        } catch (FlywayValidateException exception) {
            if (!isFailedMigrationValidation(exception)) {
                throw exception;
            }

            log.warn(
                    "Detected failed Flyway migration history for tenant database {}. Repairing and retrying migration.",
                    databaseName
            );
            flyway.repair();
            flyway.migrate();
        }
        log.info("Tenant Flyway migration completed for database: {}", databaseName);
    }

    private String buildTenantJdbcUrl(String databaseName) {
        String masterUrl = dataSourceProperties.determineUrl();
        Matcher matcher = MYSQL_JDBC_URL.matcher(masterUrl);

        if (!matcher.matches()) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Invalid MySQL JDBC URL format");
        }

        String baseUrl = matcher.group(1);
        String queryPart = matcher.group(3) != null ? matcher.group(3) : "";
        return baseUrl + databaseName + queryPart;
    }

    private boolean isFailedMigrationValidation(FlywayValidateException exception) {
        String message = exception.getMessage();
        return message != null && message.contains("Detected failed migration");
    }
}
