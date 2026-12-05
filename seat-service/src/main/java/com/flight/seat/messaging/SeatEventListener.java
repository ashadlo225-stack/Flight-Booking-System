package com.flight.seat.messaging;

import com.flight.seat.config.RabbitMQConfig;
import com.flight.seat.service.SeatInventoryService;
import com.flight.seat.service.SeatService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class SeatEventListener {

    private static final Logger logger = LoggerFactory.getLogger(SeatEventListener.class);

    @Autowired
    private SeatService seatService;

    @Autowired
    private SeatInventoryService seatInventoryService;

    /**
     * A newly created flight receives its complete seat inventory immediately. The
     * provisioning is idempotent, so a redelivered event cannot duplicate rows.
     */
    @RabbitListener(queues = RabbitMQConfig.FLIGHT_CREATED_QUEUE)
    public void handleFlightCreated(FlightCreatedEvent event) {
        if (event == null || event.getFlightId() == null) {
            return;
        }
        logger.info("Received FlightCreatedEvent for flightId: {} ({}), provisioning seats",
                event.getFlightId(), event.getFlightNumber());
        try {
            seatInventoryService.ensureSeats(event.getFlightId());
        } catch (Exception e) {
            logger.warn("Could not provision seats for new flight {}: {}",
                    event.getFlightId(), e.getMessage());
        }
    }

    @RabbitListener(queues = "seat.events.queue")
    public void handleBookingCancelled(BookingCancelledEvent event) {
        logger.info("Received BookingCancelledEvent for bookingId: {}, releasing seat: {}",
                event.getBookingId(), event.getSeatNumber());
        try {
            seatService.releaseSeatByBookingId(event.getBookingId());
        } catch (Exception e) {
            logger.error("Error releasing seat for cancelled booking: {}", e.getMessage());
        }
    }
}
