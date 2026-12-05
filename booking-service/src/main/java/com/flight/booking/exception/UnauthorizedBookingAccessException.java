package com.flight.booking.exception;

/** Raised when an authenticated customer asks for a booking or pass they do not own. */
public class UnauthorizedBookingAccessException extends RuntimeException {

    public UnauthorizedBookingAccessException(String message) {
        super(message);
    }
}
