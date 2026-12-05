package com.flight.notification.entity;

import java.util.Locale;

/**
 * Ticket categories. The set matches the category selector already rendered by
 * the customer support page and the support console filters.
 */
public enum TicketCategory {
    FLIGHT_BOOKING,
    ROUND_TRIP,
    MULTI_CITY,
    MEALS,
    CUTOFF,
    CANCELLATION,
    PAYMENT,
    CHECKIN,
    OTHER;

    /** Lenient parser used by the legacy ticket endpoint: unknown values become OTHER. */
    public static TicketCategory fromString(String value) {
        if (value == null || value.trim().isEmpty()) {
            return OTHER;
        }
        try {
            return TicketCategory.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return OTHER;
        }
    }
}
