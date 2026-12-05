package com.flight.payment.exception;

/**
 * Raised when the booking cannot be verified with booking-service. The payment fails
 * closed: no charge is recorded against an unverified booking.
 */
public class BookingServiceUnavailableException extends RuntimeException {

    public BookingServiceUnavailableException(String message) {
        super(message);
    }
}
