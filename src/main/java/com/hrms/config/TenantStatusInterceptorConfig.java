package com.hrms.config;

import com.hrms.tenant.TenantStatusInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class TenantStatusInterceptorConfig implements WebMvcConfigurer {

    private final TenantStatusInterceptor tenantStatusInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(tenantStatusInterceptor);
    }
}
