package com.hrms.tenant;

import lombok.RequiredArgsConstructor;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TenantIdentifierResolver implements CurrentTenantIdentifierResolver<String> {

    @Value("${app.multitenancy.master-catalog:defaultdb}")
    private String masterCatalog;

    @Override
    public String resolveCurrentTenantIdentifier() {
        String tenant = TenantContext.getCurrentTenant();
        return tenant != null ? tenant : masterCatalog;
    }

    @Override
    public boolean validateExistingCurrentSessions() {
        return true;
    }
}
