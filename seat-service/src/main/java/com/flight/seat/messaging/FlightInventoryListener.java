package com.flight.seat.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flight.seat.config.RabbitMQConfig;
import com.flight.seat.service.SeatInventoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Consumes flight.created messages and provisions the new flight's seat map.
 *
 * <p>The raw message is parsed instead of binding the producer's Java event
 * class, so seat-service does not need a compile-time dependency on
 * flight-service's DTOs.</p>
 */
@Component
public class FlightInventoryListener {

    private static final Logger logger = LoggerFactory.getLogger(FlightInventoryListener.class);

    @Autowired
    private SeatInventoryService seatInventoryService;

    @Autowired
    private ObjectMapper objectMapper;

    @RabbitListener(queues = RabbitMQConfig.FLIGHT_CREATED_QUEUE)
    public void handleFlightCreated(Message message) {
        try {
            JsonNode payload = objectMapper.readTree(message.getBody());
            long flightId = payload.path("flightId").asLong(0L);
            if (flightId <= 0) {
                logger.warn("flight.created message did not contain a flightId; skipping.");
                return;
            }
            int seats = seatInventoryService.ensureSeats(flightId).size();
            logger.info("Provisioned {} seats for newly created flight id {}.", seats, flightId);
        } catch (Exception e) {
            // A failed provisioning must not reject/requeue the message forever. The
            // lazy generator repairs the flight the first time its seat map is opened.
            logger.warn("Could not provision seats for a newly created flight: {}", e.getMessage());
        }
    }
}
