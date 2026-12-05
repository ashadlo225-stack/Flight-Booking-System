package com.flight.payment.exception;

/** Raised when a payment is attempted for a booking owned by a different user. */
public class UnauthorizedPaymentException extends RuntimeException {

    public UnauthorizedPaymentException(String message) {
        super(message);
    }
}
