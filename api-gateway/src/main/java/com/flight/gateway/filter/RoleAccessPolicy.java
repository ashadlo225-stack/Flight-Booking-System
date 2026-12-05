package com.flight.gateway.filter;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Role rules enforced at the gateway for operations that only staff may perform.
 *
 * <p>Services other than auth-service and check-in-service do not check roles themselves, so
 * these rules are the single place that stops a signed-in customer from, for example, deleting a
 * flight or approving a refund. Anything not listed here stays open to every signed-in user, so
 * existing customer flows are unchanged. Customer owned data (their own bookings, profile,
 * payments, check-in) is protected by the services using the verified X-User-* headers.
 */
public final class RoleAccessPolicy {

    private static final Set<String> ADMIN = Set.of("ADMIN");
    private static final Set<String> ADMIN_SUPPORT = Set.of("ADMIN", "SUPPORT");
    /** Roles that run flights, fares, aircraft and tracking. */
    private static final Set<String> OPERATIONS =
            Set.of("ADMIN", "AIRCRAFT_COMPANY_ADMIN", "AIRPORT_ADMIN", "OPERATOR");
    /** Everyone except customers. */
    private static final Set<String> STAFF =
            Set.of("ADMIN", "SUPPORT", "AIRCRAFT_COMPANY_ADMIN", "AIRPORT_ADMIN", "OPERATOR");

    private static final Pattern SEAT_ADMIN_PATHS = Pattern.compile(
            "^/api/seats/(batch|bulk|configure-cabin|cabin-config|backfill|holds/release-expired)$");
    private static final Pattern SEAT_BY_ID = Pattern.compile("^/api/seats/\\d+$");

    private static final Pattern BOOKING_SUPPORT_REVIEW = Pattern.compile(
            "^/api/bookings/(support/[^/]+/review|[^/]+/support-review)$");
    private static final Pattern BOOKING_ADMIN_REVIEW = Pattern.compile(
            "^/api/bookings/(admin/[^/]+/review|[^/]+/admin-review)$");
    private static final Pattern BOOKING_BY_ID = Pattern.compile("^/api/bookings/\\d+$");
    private static final Pattern BOOKING_CONFIRM = Pattern.compile("^/api/bookings/(confirm/[^/]+|[^/]+/confirm)$");

    private static final Pattern PAYMENT_REFUND_OR_CANCEL = Pattern.compile(
            "^/api/payments/(refund/[^/]+|cancel/[^/]+|[^/]+/refund|[^/]+/cancel)$");
    private static final Pattern INVOICE_CANCEL = Pattern.compile(
            "^/api/invoices/(cancel/[^/]+|[^/]+/cancel)$");

    private RoleAccessPolicy() {
    }

    /**
     * @param role   the role claim from the verified JWT ("ADMIN" or "ROLE_ADMIN")
     * @param method the HTTP method
     * @param path   the request path, with or without the "/api" prefix
     * @return true when the role may call this operation
     */
    public static boolean isAllowed(String role, String method, String path) {
        String r = normalizeRole(role);
        String m = method == null ? "" : method.toUpperCase(Locale.ROOT);
        String p = normalizePath(path);
        boolean write = m.equals("POST") || m.equals("PUT") || m.equals("PATCH") || m.equals("DELETE");

        // Flights, aircraft, meals, schedules, fares and tracking: only operations staff may change them.
        if (write && (startsWithSegment(p, "/api/flights")
                || startsWithSegment(p, "/api/fares")
                || startsWithSegment(p, "/api/flight-tracking"))) {
            return OPERATIONS.contains(r);
        }

        // Seats: cabin setup and direct seat edits are staff only; hold, book, release and
        // check-in stay open because customers use them while booking.
        if (write && startsWithSegment(p, "/api/seats")) {
            if (SEAT_ADMIN_PATHS.matcher(p).matches()
                    || ((m.equals("PUT") || m.equals("DELETE")) && SEAT_BY_ID.matcher(p).matches())) {
                return OPERATIONS.contains(r);
            }
            return true;
        }

        if (startsWithSegment(p, "/api/bookings")) {
            // Listing every booking, or every booking on a flight, is staff only.
            if (m.equals("GET") && (p.equals("/api/bookings") || startsWithSegment(p, "/api/bookings/flight"))) {
                return STAFF.contains(r);
            }
            // Review queues and decisions.
            if (m.equals("GET") && (p.equals("/api/bookings/cancellations/pending-support")
                    || p.equals("/api/bookings/support/pending-cancellations"))) {
                return ADMIN_SUPPORT.contains(r);
            }
            if (m.equals("GET") && (p.equals("/api/bookings/refunds/pending-admin")
                    || p.equals("/api/bookings/admin/pending-refunds"))) {
                return ADMIN.contains(r);
            }
            if (m.equals("POST") && BOOKING_SUPPORT_REVIEW.matcher(p).matches()) {
                return ADMIN_SUPPORT.contains(r);
            }
            if (m.equals("POST") && BOOKING_ADMIN_REVIEW.matcher(p).matches()) {
                return ADMIN.contains(r);
            }
            // Confirming marks a booking paid. Customers never do this: payment-service confirms after a
            // real payment, calling booking-service directly rather than through the gateway.
            if (write && BOOKING_CONFIRM.matcher(p).matches()) {
                return STAFF.contains(r);
            }
            // Editing or deleting a booking record directly.
            if ((m.equals("PUT") || m.equals("DELETE")) && BOOKING_BY_ID.matcher(p).matches()) {
                return ADMIN_SUPPORT.contains(r);
            }
            return true;
        }

        // Refunds and payment/invoice cancellation are handled by support or admin.
        if (write && startsWithSegment(p, "/api/payments") && PAYMENT_REFUND_OR_CANCEL.matcher(p).matches()) {
            return ADMIN_SUPPORT.contains(r);
        }
        if (write && startsWithSegment(p, "/api/invoices") && INVOICE_CANCEL.matcher(p).matches()) {
            return ADMIN_SUPPORT.contains(r);
        }

        return true;
    }

    private static String normalizeRole(String role) {
        if (role == null) {
            return "";
        }
        String r = role.trim().toUpperCase(Locale.ROOT);
        return r.startsWith("ROLE_") ? r.substring(5) : r;
    }

    /** Gateway routes accept both "/api/x" and "/x"; rules are written against the "/api" form. */
    private static String normalizePath(String path) {
        String p = path == null ? "" : path.trim().toLowerCase(Locale.ROOT);
        while (p.length() > 1 && p.endsWith("/")) {
            p = p.substring(0, p.length() - 1);
        }
        return p.startsWith("/api/") || p.equals("/api") ? p : "/api" + (p.startsWith("/") ? p : "/" + p);
    }

    private static boolean startsWithSegment(String path, String prefix) {
        return path.equals(prefix) || path.startsWith(prefix + "/");
    }
}
