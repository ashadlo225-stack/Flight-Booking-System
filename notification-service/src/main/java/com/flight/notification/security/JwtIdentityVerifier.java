package com.flight.notification.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import java.util.Optional;

/**
 * Verifies the SkyWings access token (same HMAC secret as auth-service and the
 * API gateway) so the notification service can derive the caller's identity from
 * signed claims instead of trusting headers or request bodies.
 */
@Component
public class JwtIdentityVerifier {

    private static final Logger logger = LoggerFactory.getLogger(JwtIdentityVerifier.class);

    @Value("${jwt.secret}")
    private String secret;

    public Optional<RequestIdentity> verifyBearerToken(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            return Optional.empty();
        }
        String token = authorizationHeader.substring(7).trim();
        if (token.isEmpty()) {
            return Optional.empty();
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            Long userId = extractLong(claims.get("userId"));
            String email = claims.get("email") != null ? claims.get("email").toString() : claims.getSubject();
            String fullName = claims.get("fullName") != null ? claims.get("fullName").toString() : null;
            String role = claims.get("role") != null ? claims.get("role").toString() : null;

            if (userId == null) {
                logger.warn("Rejected JWT without a userId claim");
                return Optional.empty();
            }
            return Optional.of(new RequestIdentity(userId, email, fullName, role));
        } catch (Exception ex) {
            logger.warn("Rejected access token: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    private Long extractLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value instanceof String) {
            try {
                return Long.parseLong(((String) value).trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private SecretKey signingKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }
}
