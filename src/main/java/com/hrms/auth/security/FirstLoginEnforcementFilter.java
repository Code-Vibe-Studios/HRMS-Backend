package com.hrms.auth.security;

import com.hrms.common.enums.Role;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class FirstLoginEnforcementFilter extends OncePerRequestFilter {

    private static final Set<String> ALLOWED_PATHS = Set.of(
            "/auth/change-password",
            "/auth/reset-password",
            "/profile/password",
            "/logout"
    );

    private final UserRepository userRepository;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod()) || isAllowedPath(extractPath(request))) {
            filterChain.doFilter(request, response);
            return;
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthenticatedUser user)) {
            filterChain.doFilter(request, response);
            return;
        }

        if (user.role() == Role.SUPER_ADMIN) {
            filterChain.doFilter(request, response);
            return;
        }

        UserEntity currentUser = userRepository.findActiveById(user.userId()).orElse(null);
        if (currentUser != null && currentUser.isFirstLogin()) {
            response.sendError(HttpStatus.FORBIDDEN.value(), "Password change is required before accessing this resource");
            return;
        }

        filterChain.doFilter(request, response);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = extractPath(request);
        return path.startsWith("/error") || path.startsWith("/uploads/tenant-logos/");
    }

    private boolean isAllowedPath(String path) {
        return ALLOWED_PATHS.stream().anyMatch(path::startsWith);
    }

    private String extractPath(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        return servletPath != null && !servletPath.isBlank() ? servletPath : request.getRequestURI();
    }
}
