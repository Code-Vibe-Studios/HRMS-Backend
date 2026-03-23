package com.hrms.auth.security;

import com.hrms.common.enums.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    private final SecretKey signingKey;
    private final long expirationMillis;

    public JwtService(
            @Value("${app.jwt.secret}") String jwtSecret,
            @Value("${app.jwt.expiration-millis:86400000}") long expirationMillis
    ) {
        this.signingKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        this.expirationMillis = expirationMillis;
    }

    public String generateToken(AuthenticatedUser user) {
        Instant now = Instant.now();
        Instant expiry = now.plusMillis(expirationMillis);

        return Jwts.builder()
                .subject(user.email())
                .claim("userId", user.userId())
                .claim("role", user.role().name())
                .claim("tenantId", user.tenantId() != null ? user.tenantId().toString() : null)
                .claim("databaseName", user.databaseName())
                .claim("isFirstLogin", user.isFirstLogin())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(signingKey)
                .compact();
    }

    public AuthenticatedUser parseToken(String token) {
        if (token == null || token.isBlank()) {
            throw new JwtException("JWT token is missing");
        }

        try {
            // parseSignedClaims verifies signature and expiration before returning claims.
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String userId = requiredClaim(claims, "userId");
            String role = requiredClaim(claims, "role");
            String tenantId = claims.get("tenantId", String.class);
            String databaseName = claims.get("databaseName", String.class);
            Boolean isFirstLogin = claims.get("isFirstLogin", Boolean.class);

            return AuthenticatedUser.builder()
                    .userId(userId)
                    .email(requiredSubject(claims))
                    .role(Role.valueOf(role))
                    .tenantId(tenantId != null ? UUID.fromString(tenantId) : null)
                    .databaseName(databaseName)
                    .isFirstLogin(Boolean.TRUE.equals(isFirstLogin))
                    .build();
        } catch (JwtException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new JwtException("Malformed JWT token", exception);
        }
    }

    private String requiredClaim(Claims claims, String key) {
        String value = claims.get(key, String.class);
        if (value == null || value.isBlank()) {
            throw new JwtException("JWT missing required claim: " + key);
        }
        return value;
    }

    private String requiredSubject(Claims claims) {
        String subject = claims.getSubject();
        if (subject == null || subject.isBlank()) {
            throw new JwtException("JWT missing subject");
        }
        return subject;
    }
}
