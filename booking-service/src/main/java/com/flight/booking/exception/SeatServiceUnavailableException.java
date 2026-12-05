package com.flight.booking.exception;

/**
 * Seat availability could not be revalidated with seat-service. The booking is
 * refused so a payment can never be taken for a seat that may already be gone.
 */
public class SeatServiceUnavailableException extends RuntimeException {

    public SeatServiceUnavailableException(String message) {
        super(message);
    }
}
