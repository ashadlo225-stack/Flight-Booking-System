package com.flight.notification.exception;

/** Thrown when a request carries a value outside the accepted set (HTTP 400). */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
