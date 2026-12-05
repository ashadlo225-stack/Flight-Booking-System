package com.flight.booking.exception;

/**
 * The selected meals could not be verified against flight-service, so the
 * booking is refused rather than charged with an unverified price.
 */
public class MealServiceUnavailableException extends RuntimeException {

    public MealServiceUnavailableException(String message) {
        super(message);
    }
}
