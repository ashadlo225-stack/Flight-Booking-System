package com.flight.notification.exception;

/**
 * Thrown when an authenticated caller is not allowed to touch a resource
 * (another customer's ticket, or a support-only action). HTTP 403.
 */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
