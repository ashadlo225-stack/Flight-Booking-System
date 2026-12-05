package com.flight.notification.exception;

/** Thrown when a ticket operation is not allowed in its current state (HTTP 409). */
public class InvalidTicketStateException extends RuntimeException {

    public InvalidTicketStateException(String message) {
        super(message);
    }
}
