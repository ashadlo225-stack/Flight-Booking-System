package com.flight.notification.security;

import com.flight.notification.exception.UnauthorizedException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketIdentityResolverTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    @Mock
    private HttpServletRequest request;

    private JwtIdentityVerifier verifier;
    private TicketIdentityResolver resolver;

    @BeforeEach
    void setUp() {
        verifier = new JwtIdentityVerifier();
        ReflectionTestUtils.setField(verifier, "secret", SECRET);
        resolver = new TicketIdentityResolver(verifier);
    }

    private String token(String secret, long userId, String role) {
        Date now = new Date();
        return Jwts.builder()
                .setSubject("priya@skywings.com")
                .claim("userId", userId)
                .claim("email", "priya@skywings.com")
                .claim("fullName", "Priya Raman")
                .claim("role", role)
                .setIssuedAt(now)
                .setExpiration(new Date(now.getTime() + 60000))
                .signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256)
                .compact();
    }

    @Test
    @DisplayName("verifyBearerToken - extracts identity from a signed token")
    void verifiesSignedToken() {
        RequestIdentity identity = verifier.verifyBearerToken("Bearer " + token(SECRET, 42L, "ROLE_SUPPORT")).orElseThrow();

        assertEquals(42L, identity.userId());
        assertEquals("priya@skywings.com", identity.email());
        assertEquals("Priya Raman", identity.fullName());
        assertTrue(identity.isTicketAgent());
    }

    @Test
    @DisplayName("verifyBearerToken - rejects a token signed with another secret")
    void rejectsForeignSignature() {
        String foreign = token("1111111111111111111111111111111111111111111111111111111111111111", 42L, "ROLE_ADMIN");

        assertTrue(verifier.verifyBearerToken("Bearer " + foreign).isEmpty());
    }

    @Test
    @DisplayName("verifyBearerToken - rejects a tampered token and non-bearer values")
    void rejectsTamperedToken() {
        String valid = token(SECRET, 42L, "ROLE_CUSTOMER");
        String tampered = valid.substring(0, valid.length() - 2) + (valid.endsWith("a") ? "bb" : "aa");

        assertTrue(verifier.verifyBearerToken("Bearer " + tampered).isEmpty());
        assertTrue(verifier.verifyBearerToken(null).isEmpty());
        assertTrue(verifier.verifyBearerToken("Basic abc").isEmpty());
    }

    @Test
    @DisplayName("requireIdentity - a customer role is not a ticket agent")
    void customerIsNotAgent() {
        RequestIdentity identity = verifier.verifyBearerToken("Bearer " + token(SECRET, 42L, "CUSTOMER")).orElseThrow();

        assertEquals("ROLE_CUSTOMER", identity.normalizedRole());
        assertFalse(identity.isTicketAgent());
    }

    @Test
    @DisplayName("requireIdentity - a forged X-User-Id header without a token is ignored")
    void forgedHeadersAreIgnored() {
        when(request.getHeader(HttpHeaders.AUTHORIZATION)).thenReturn(null);

        assertThrows(UnauthorizedException.class, () -> resolver.requireIdentity(request));
        // Identity headers are never consulted: only the signed token counts.
        verify(request, never()).getHeader("X-User-Id");
        verify(request, never()).getHeader("X-User-Role");
    }

    @Test
    @DisplayName("requireIdentity - returns the token subject for a valid request")
    void resolvesValidRequest() {
        when(request.getHeader(HttpHeaders.AUTHORIZATION)).thenReturn("Bearer " + token(SECRET, 7L, "ROLE_ADMIN"));

        RequestIdentity identity = resolver.requireIdentity(request);

        assertEquals(7L, identity.userId());
        assertTrue(identity.isTicketAgent());
    }
}
