package com.flight.notification.security;

import java.util.Locale;

/**
 * The authenticated caller of a support request, resolved on the server from the
 * verified JWT (never from a request body or query parameter).
 *
 * @param userId   authenticated user id (from the {@code userId} JWT claim)
 * @param email    authenticated email (JWT subject)
 * @param fullName display name from the JWT, may be null
 * @param role     role claim, e.g. ROLE_CUSTOMER / ROLE_SUPPORT / ROLE_ADMIN
 */
public record RequestIdentity(Long userId, String email, String fullName, String role) {

    public static final String ROLE_ADMIN = "ROLE_ADMIN";
    public static final String ROLE_SUPPORT = "ROLE_SUPPORT";

    /** Normalizes "ADMIN", "ROLE_ADMIN", lower case variants to the ROLE_* form. */
    public String normalizedRole() {
        if (role == null || role.isBlank()) {
            return "ROLE_CUSTOMER";
        }
        String upper = role.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        return upper.startsWith("ROLE_") ? upper : "ROLE_" + upper;
    }

    /** Support agents and administrators may work on every ticket. */
    public boolean isTicketAgent() {
        String r = normalizedRole();
        return ROLE_ADMIN.equals(r) || ROLE_SUPPORT.equals(r);
    }

    public String displayName() {
        if (fullName != null && !fullName.isBlank()) {
            return fullName.trim();
        }
        if (email != null && !email.isBlank()) {
            int at = email.indexOf('@');
            return at > 0 ? email.substring(0, at) : email;
        }
        return "User #" + userId;
    }
}
