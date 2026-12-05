package com.flight.search.messaging;

import com.flight.search.service.SearchService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Keeps the search index in step with flight events from {@code search.events.queue}.
 *
 * <p>The queue carries several event types on different routing keys, so this listener uses a
 * single consumer with one {@link RabbitHandler} per event type: the handler is chosen from the
 * converted payload type (see the type mapping in the search RabbitMQConfig). Declaring one
 * {@code @RabbitListener} per event type instead would put several competing consumers on the
 * same queue, so a delete event could be handled as a create or update.</p>
 */
@Component
@RabbitListener(queues = "search.events.queue")
public class SearchEventListener {

    private static final Logger logger = LoggerFactory.getLogger(SearchEventListener.class);

    @Autowired
    private SearchService searchService;

    @RabbitHandler
    public void handleFlightCreated(FlightCreatedEvent event) {
        logger.info("Received FlightCreatedEvent for flightId: {}", event.getFlightId());
        try {
            searchService.updateOrIndexFlight(event.getFlightId());
        } catch (Exception e) {
            logger.error("Error processing FlightCreatedEvent: {}", e.getMessage());
        }
    }

    /** Also receives flight.rescheduled events, which mean the same thing for the index: re-read the flight. */
    @RabbitHandler
    public void handleFlightUpdated(FlightUpdatedEvent event) {
        logger.info("Received FlightUpdatedEvent for flightId: {}", event.getFlightId());
        try {
            searchService.updateOrIndexFlight(event.getFlightId());
        } catch (Exception e) {
            logger.error("Error processing FlightUpdatedEvent: {}", e.getMessage());
        }
    }

    @RabbitHandler
    public void handleFlightDeleted(FlightDeletedEvent event) {
        logger.info("Received FlightDeletedEvent for flightId: {}", event.getFlightId());
        try {
            searchService.removeFlightFromIndex(event.getFlightId());
        } catch (Exception e) {
            logger.error("Error processing FlightDeletedEvent: {}", e.getMessage());
        }
    }
}
