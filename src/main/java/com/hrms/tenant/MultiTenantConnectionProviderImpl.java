package com.hrms.tenant;

import org.hibernate.engine.jdbc.connections.spi.MultiTenantConnectionProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.io.Serial;
import java.sql.Connection;
import java.sql.SQLException;

@Component
public class MultiTenantConnectionProviderImpl implements MultiTenantConnectionProvider<String> {

    @Serial
    private static final long serialVersionUID = 1L;

    private final DataSource dataSource;

    @Value("${app.multitenancy.master-catalog:defaultdb}")
    private String masterCatalog;

    public MultiTenantConnectionProviderImpl(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Connection getAnyConnection() throws SQLException {
        Connection connection = dataSource.getConnection();
        try {
            connection.setCatalog(masterCatalog);
            return connection;
        } catch (SQLException ex) {
            connection.close();
            throw new SQLException(
                    "Failed to set master catalog '" + masterCatalog + "' in getAnyConnection. "
                            + "Verify app.multitenancy.master-catalog and datasource database access.",
                    ex
            );
        }
    }

    @Override
    public void releaseAnyConnection(Connection connection) throws SQLException {
        try {
            connection.setCatalog(masterCatalog);
        } finally {
            connection.close();
        }
    }

    @Override
    public Connection getConnection(String tenantIdentifier) throws SQLException {
        Connection connection = dataSource.getConnection();
        try {
            // Never fall back silently to master; tenant id must be explicit for tenant-scoped work.
            if (tenantIdentifier == null || tenantIdentifier.isBlank()) {
                throw new SQLException("Invalid tenant identifier");
            }
            connection.setCatalog(tenantIdentifier);
            return connection;
        } catch (SQLException ex) {
            connection.close();
            throw new SQLException("Failed to switch catalog to tenant: " + tenantIdentifier, ex);
        }
    }

    @Override
    public void releaseConnection(String tenantIdentifier, Connection connection) throws SQLException {
        try {
            connection.setCatalog(masterCatalog);
        } finally {
            connection.close();
        }
    }

    @Override
    public boolean supportsAggressiveRelease() {
        return false;
    }

    @Override
    public boolean isUnwrappableAs(Class<?> unwrapType) {
        return MultiTenantConnectionProvider.class.equals(unwrapType)
                || MultiTenantConnectionProviderImpl.class.isAssignableFrom(unwrapType);
    }

    @Override
    public <T> T unwrap(Class<T> unwrapType) {
        if (isUnwrappableAs(unwrapType)) {
            return unwrapType.cast(this);
        }
        throw new IllegalArgumentException("Cannot unwrap to type: " + unwrapType);
    }
}
