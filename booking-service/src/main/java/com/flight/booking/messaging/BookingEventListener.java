package com.flight.booking.messaging;

import com.flight.booking.config.RabbitMQConfig;
import com.flight.booking.service.BookingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Consumes payment and check-in events for bookings from {@code booking.events.queue}.
 *
 * <p>The queue carries several event types on different routing keys, so this listener
 * uses a single consumer with one {@link RabbitHandler} per event type: the handler is
 * chosen from the converted payload type. Declaring one {@code @RabbitListener} per event
 * type instead would put several competing consumers on the same queue, letting a
 * {@code payment.success} message be handled as a payment failure.</p>
 */
@Component
@RabbitListener(queues = RabbitMQConfig.BOOKING_QUEUE)
public class BookingEventListener {

    private static final Logger logger = LoggerFactory.getLogger(BookingEventListener.class);

    @Autowired
    private BookingService bookingService;

    @RabbitHandler
    public void handlePaymentSuccess(PaymentSuccessfulEvent event) {
        logger.info("Received PaymentSuccessfulEvent for bookingId: {}, paymentId: {}",
                event.getBookingId(), event.getPaymentId());
        try {
            bookingService.handlePaymentSuccess(event.getBookingId(), event.getPaymentId());
        } catch (Exception e) {
            logger.error("Error processing PaymentSuccessfulEvent: {}", e.getMessage());
        }
    }

    @RabbitHandler
    public void handlePaymentFailed(PaymentFailedEvent event) {
        logger.info("Received PaymentFailedEvent for bookingId: {}, reason: {}",
                event.getBookingId(), event.getReason());
        try {
            bookingService.handlePaymentFailure(event.getBookingId(), event.getReason());
        } catch (Exception e) {
            logger.error("Error processing PaymentFailedEvent: {}", e.getMessage());
        }
    }

    @RabbitHandler
    public void handleCheckInCompleted(CheckInCompletedEvent event) {
        logger.info("Received CheckInCompletedEvent for bookingId: {}", event.getBookingId());
        try {
            bookingService.handleCheckInCompleted(event.getBookingId());
        } catch (Exception e) {
            logger.error("Error processing CheckInCompletedEvent: {}", e.getMessage());
        }
    }
}
