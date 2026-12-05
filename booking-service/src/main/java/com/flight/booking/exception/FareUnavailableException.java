package com.flight.booking.exception;

/**
 * Raised when the price of a booking cannot be verified against fare-service.
 *
 * <p>A booking is never priced from the amount supplied by the browser, so a flight
 * whose fare is missing (or a fare-service that cannot be reached) fails the booking
 * explicitly instead of charging an unverified amount.</p>
 */
public class FareUnavailableException extends RuntimeException {

    public FareUnavailableException(String message) {
        super(message);
    }
}
