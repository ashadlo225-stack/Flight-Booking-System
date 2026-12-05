package com.flight.notification.security;

import com.flight.notification.exception.UnauthorizedException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

/**
 * Resolves the authenticated caller for support-ticket requests.
 *
 * The identity always comes from the cryptographically verified access token
 * (Authorization: Bearer ...), which the caller cannot forge. A client-supplied
 * header or body field can never select the customer whose tickets are read or
 * written, which is what previously made ticket ownership meaningless.
 */
@Component
public class TicketIdentityResolver {

    private final JwtIdentityVerifier jwtIdentityVerifier;

    public TicketIdentityResolver(JwtIdentityVerifier jwtIdentityVerifier) {
        this.jwtIdentityVerifier = jwtIdentityVerifier;
    }

    /** @throws UnauthorizedException when no valid token is present. */
    public RequestIdentity requireIdentity(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        return jwtIdentityVerifier.verifyBearerToken(header)
                .orElseThrow(() -> new UnauthorizedException(
                        "A valid access token is required to access support tickets."));
    }
}
