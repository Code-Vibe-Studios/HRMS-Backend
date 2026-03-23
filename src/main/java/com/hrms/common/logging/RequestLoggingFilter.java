package com.hrms.common.logging;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Slf4j
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class RequestLoggingFilter extends OncePerRequestFilter {

    private static final String MDC_TENANT = "tenant";
    private static final String MDC_USER = "user";
    private static final String MDC_PATH = "path";
    private static final String MDC_METHOD = "method";

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().startsWith("/error");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        long startNanos = System.nanoTime();

        try {
            putBaseRequestFields(request);
            putSecurityFields();
            filterChain.doFilter(request, response);
        } finally {
            // Refresh fields before final log in case auth/tenant context changed during the request.
            putSecurityFields();

            long durationMs = (System.nanoTime() - startNanos) / 1_000_000;
            log.info(
                    "[tenant={}][user={}][path={}][method={}][status={}][durationMs={}] request-complete",
                    MDC.get(MDC_TENANT),
                    MDC.get(MDC_USER),
                    MDC.get(MDC_PATH),
                    MDC.get(MDC_METHOD),
                    response.getStatus(),
                    durationMs
            );

            clearMdcFields();
        }
    }

    private void putBaseRequestFields(HttpServletRequest request) {
        MDC.put(MDC_PATH, request.getRequestURI());
        MDC.put(MDC_METHOD, request.getMethod());
    }

    private void putSecurityFields() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        String tenant = TenantContext.getCurrentTenant();
        String user = "anonymous";

        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser principal) {
            user = principal.userId() != null ? principal.userId() : principal.email();
            if ((tenant == null || tenant.isBlank()) && principal.databaseName() != null) {
                tenant = principal.databaseName();
            }
        }

        MDC.put(MDC_TENANT, tenant != null && !tenant.isBlank() ? tenant : "none");
        MDC.put(MDC_USER, user);
    }

    private void clearMdcFields() {
        MDC.remove(MDC_TENANT);
        MDC.remove(MDC_USER);
        MDC.remove(MDC_PATH);
        MDC.remove(MDC_METHOD);
    }
}
