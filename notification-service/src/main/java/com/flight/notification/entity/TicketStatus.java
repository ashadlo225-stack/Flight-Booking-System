package com.flight.notification.entity;

import java.util.EnumSet;
import java.util.Set;

/**
 * Support ticket lifecycle:
 *
 * OPEN -> IN_PROGRESS -> AWAITING_CUSTOMER -> IN_PROGRESS -> RESOLVED -> CLOSED
 *
 * RESOLVED and CLOSED tickets may be reopened (moved back to IN_PROGRESS).
 * The allowed transitions are enforced on the server so a ticket can never be
 * resolved or closed from the customer side and can never skip the workflow.
 */
public enum TicketStatus {
    OPEN,
    IN_PROGRESS,
    AWAITING_CUSTOMER,
    RESOLVED,
    CLOSED;

    /** Statuses a ticket in this state may be moved to by an authorized support agent. */
    public Set<TicketStatus> allowedNextStatuses() {
        switch (this) {
            case OPEN:
                return EnumSet.of(IN_PROGRESS, AWAITING_CUSTOMER, RESOLVED, CLOSED);
            case IN_PROGRESS:
                return EnumSet.of(AWAITING_CUSTOMER, RESOLVED, CLOSED);
            case AWAITING_CUSTOMER:
                return EnumSet.of(IN_PROGRESS, RESOLVED, CLOSED);
            case RESOLVED:
                return EnumSet.of(IN_PROGRESS, CLOSED);
            case CLOSED:
                return EnumSet.of(IN_PROGRESS);
            default:
                return EnumSet.noneOf(TicketStatus.class);
        }
    }

    /** A no-op status change (X -> X) is rejected as an invalid transition. */
    public boolean canTransitionTo(TicketStatus target) {
        return target != null && target != this && allowedNextStatuses().contains(target);
    }

    /** Ticket is resolved or closed: only a reopen moves it forward again. */
    public boolean isReopenable() {
        return this == RESOLVED || this == CLOSED;
    }

    /** Closed tickets no longer accept customer replies. */
    public boolean acceptsMessages() {
        return this != CLOSED;
    }
}
