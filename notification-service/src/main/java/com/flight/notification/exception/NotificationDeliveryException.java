package com.flight.notification.exception;

/**
 * Signals that an email was accepted by the application but not delivered by SMTP.
 * Throwing it from the AMQP listener lets the container retry the message with the
 * bounded retry policy configured in application.properties.
 */
public class NotificationDeliveryException extends RuntimeException {

    public NotificationDeliveryException(String message) {
        super(message);
    }

    public NotificationDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }
}
