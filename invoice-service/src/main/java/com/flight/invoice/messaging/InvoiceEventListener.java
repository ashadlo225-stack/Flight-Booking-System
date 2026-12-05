package com.flight.invoice.messaging;

import com.flight.invoice.config.RabbitMQConfig;
import com.flight.invoice.service.InvoiceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Consumes payment and cancellation events for invoices from {@code invoice.events.queue}.
 *
 * <p>A single consumer with one {@link RabbitHandler} per event type: the handler is
 * chosen from the converted payload type. One {@code @RabbitListener} per event type would
 * create competing consumers on the same queue, so a {@code payment.success} message could
 * be handled as a cancellation and cancel the invoice of a paid booking.</p>
 */
@Component
@RabbitListener(queues = RabbitMQConfig.INVOICE_QUEUE)
public class InvoiceEventListener {

    private static final Logger logger = LoggerFactory.getLogger(InvoiceEventListener.class);

    @Autowired
    private InvoiceService invoiceService;

    @RabbitHandler
    public void handlePaymentSuccess(PaymentSuccessfulEvent event) {
        logger.info("Received PaymentSuccessfulEvent for bookingId: {}, generating invoice...", event.getBookingId());
        try {
            invoiceService.handlePaymentSuccess(
                    event.getPaymentId(),
                    event.getBookingId(),
                    event.getUserId(),
                    event.getAmount()
            );
        } catch (Exception e) {
            logger.error("Error generating invoice from PaymentSuccessfulEvent: {}", e.getMessage());
        }
    }

    @RabbitHandler
    public void handleBookingCancelled(BookingCancelledEvent event) {
        logger.info("Received BookingCancelledEvent for bookingId: {}, cancelling invoice...", event.getBookingId());
        try {
            invoiceService.handleBookingCancelled(event.getBookingId());
        } catch (Exception e) {
            logger.error("Error cancelling invoice from BookingCancelledEvent: {}", e.getMessage());
        }
    }
}
