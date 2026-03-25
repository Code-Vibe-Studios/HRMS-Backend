package com.hrms.auth.security;

import com.hrms.common.enums.Role;
import com.hrms.master.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String TOKEN_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final UserRepository userRepository;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String authorizationHeader = request.getHeader(HttpHeaders.AUTHORIZATION);

        if (authorizationHeader == null || !authorizationHeader.startsWith(TOKEN_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authorizationHeader.substring(TOKEN_PREFIX.length());

        try {
            AuthenticatedUser authenticatedUser = jwtService.parseToken(token);
            validateTenantClaims(authenticatedUser);
            validateActiveUser(authenticatedUser);

            if (SecurityContextHolder.getContext().getAuthentication() == null) {
                UsernamePasswordAuthenticationToken authenticationToken =
                        new UsernamePasswordAuthenticationToken(
                                authenticatedUser,
                                null,
                                authenticatedUser.getAuthorities());
                authenticationToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authenticationToken);
            }

            filterChain.doFilter(request, response);
        } catch (Exception exception) {
            SecurityContextHolder.clearContext();
            response.sendError(HttpStatus.UNAUTHORIZED.value(), "Invalid or expired JWT token");
        }
    }

    private void validateActiveUser(AuthenticatedUser authenticatedUser) {
        if (!userRepository.existsByIdAndIsDeletedFalse(authenticatedUser.userId())) {
            throw new IllegalArgumentException("Deleted or unknown user");
        }
    }

    private void validateTenantClaims(AuthenticatedUser authenticatedUser) {
        if (authenticatedUser.role() != Role.SUPER_ADMIN) {
            if (authenticatedUser.tenantId() == null || authenticatedUser.databaseName() == null
                    || authenticatedUser.databaseName().isBlank()) {
                throw new IllegalArgumentException("Missing tenant claims for tenant-scoped user");
            }
        }
    }
}
