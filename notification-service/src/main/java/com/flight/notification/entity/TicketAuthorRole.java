package com.flight.notification.entity;

/** Who wrote a ticket message. SYSTEM entries are lifecycle events added by the server. */
public enum TicketAuthorRole {
    CUSTOMER,
    SUPPORT,
    SYSTEM
}
