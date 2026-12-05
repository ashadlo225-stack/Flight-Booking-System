package com.flight.notification.entity;

/**
 * Ticket priority. Values mirror the priority selector already used by the
 * customer support page (NORMAL / HIGH / URGENT) plus LOW for internal triage.
 */
public enum TicketPriority {
    LOW,
    NORMAL,
    HIGH,
    URGENT;

    public static TicketPriority fromString(String value) {
        if (value == null || value.trim().isEmpty()) {
            return NORMAL;
        }
        try {
            return TicketPriority.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return NORMAL;
        }
    }

    /** Higher value = more important; used for sorting tickets by priority. */
    public int weight() {
        switch (this) {
            case URGENT:
                return 4;
            case HIGH:
                return 3;
            case NORMAL:
                return 2;
            default:
                return 1;
        }
    }
}
