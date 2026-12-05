package com.flight.notification.exception;

/** Thrown when a request has no verifiable authenticated identity (HTTP 401). */
public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException(String message) {
        super(message);
    }
}
