package com.hrms.tenant;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.common.exception.TenantRequiredException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class TenantFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            AuthenticatedUser currentUser = extractCurrentUser();
            String requestPath = extractPath(request);

            enforceSuperAdminAccessRules(currentUser, requestPath);
            enforceTenantRequirement(currentUser, request);

            if (currentUser != null && currentUser.databaseName() != null && !currentUser.databaseName().isBlank()) {
                TenantContext.setCurrentTenant(currentUser.databaseName());
            }

            filterChain.doFilter(request, response);
        } catch (ApiException exception) {
            response.sendError(exception.getStatus().value(), exception.getMessage());
        } finally {
            TenantContext.clear();
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = extractPath(request);
        return path.startsWith("/error") || path.startsWith("/uploads/tenant-logos/");
    }

    private AuthenticatedUser extractCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user) {
            return user;
        }
        return null;
    }

    private void enforceSuperAdminAccessRules(AuthenticatedUser currentUser, String requestPath) {
        if (currentUser != null && currentUser.role() == Role.SUPER_ADMIN && !isSuperAdminAllowedPath(requestPath)) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "SUPER_ADMIN can only access /auth, /tenants, /profile, and /super-admin endpoints"
            );
        }
    }

    private void enforceTenantRequirement(AuthenticatedUser currentUser, HttpServletRequest request) {
        if (!requiresTenant(request)) {
            return;
        }

        if (currentUser == null || currentUser.databaseName() == null || currentUser.databaseName().isBlank()) {
            throw new TenantRequiredException("Tenant context is required for this API");
        }
    }

    private boolean requiresTenant(HttpServletRequest request) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return false;
        }
        String path = extractPath(request);
        return !(path.startsWith("/auth")
                || path.startsWith("/api/auth")
                || path.startsWith("/tenants")
                || path.startsWith("/api/tenants")
                || path.startsWith("/uploads")
                || path.startsWith("/profile")
                || path.startsWith("/api/profile")
                || path.startsWith("/super-admin")
                || path.startsWith("/api/super-admin"));
    }

    private boolean isSuperAdminAllowedPath(String path) {
        return path.startsWith("/auth")
                || path.startsWith("/api/auth")
                || path.startsWith("/tenants")
                || path.startsWith("/api/tenants")
                || path.startsWith("/uploads")
                || path.startsWith("/profile")
                || path.startsWith("/api/profile")
                || path.startsWith("/super-admin")
                || path.startsWith("/api/super-admin");
    }

    private String extractPath(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        return servletPath != null && !servletPath.isBlank() ? servletPath : request.getRequestURI();
    }
}
