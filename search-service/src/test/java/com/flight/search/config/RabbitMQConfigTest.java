package com.flight.search.config;

import com.flight.search.messaging.FlightCreatedEvent;
import com.flight.search.messaging.FlightDeletedEvent;
import com.flight.search.messaging.FlightUpdatedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.MessageConverter;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

/**
 * flight-service stamps every message with its own class name in the __TypeId__ header, a class that
 * does not exist in this service. These tests send messages exactly as flight-service does and check
 * they still convert to search-service's own event classes.
 */
class RabbitMQConfigTest {

    private final MessageConverter converter = new RabbitMQConfig().jsonMessageConverter();

    private Object convert(String publisherClassName, String json) {
        MessageProperties props = new MessageProperties();
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        props.setContentEncoding("UTF-8");
        props.setHeader("__TypeId__", publisherClassName);
        return converter.fromMessage(new Message(json.getBytes(StandardCharsets.UTF_8), props));
    }

    @Test
    @DisplayName("flight.created from flight-service becomes a FlightCreatedEvent")
    void createdEvent() {
        Object event = convert("com.flight.flight.messaging.FlightCreatedEvent",
                "{\"flightId\":42,\"flightNumber\":\"SW-1\",\"unknownField\":true}");
        assertInstanceOf(FlightCreatedEvent.class, event);
        assertEquals(42L, ((FlightCreatedEvent) event).getFlightId());
    }

    @Test
    @DisplayName("flight.updated from flight-service becomes a FlightUpdatedEvent")
    void updatedEvent() {
        Object event = convert("com.flight.flight.messaging.FlightUpdatedEvent", "{\"flightId\":7}");
        assertInstanceOf(FlightUpdatedEvent.class, event);
        assertEquals(7L, ((FlightUpdatedEvent) event).getFlightId());
    }

    @Test
    @DisplayName("flight.rescheduled is handled as an update: the flight is simply re-indexed")
    void rescheduledEventIsTreatedAsUpdate() {
        Object event = convert("com.flight.flight.messaging.FlightRescheduledEvent",
                "{\"flightId\":9,\"newDepartureDate\":[2026,11,2],\"newDepartureTime\":[14,45]}");
        assertInstanceOf(FlightUpdatedEvent.class, event);
        assertEquals(9L, ((FlightUpdatedEvent) event).getFlightId());
    }

    @Test
    @DisplayName("flight.deleted from flight-service becomes a FlightDeletedEvent, never a create or update")
    void deletedEvent() {
        Object event = convert("com.flight.flight.messaging.FlightDeletedEvent", "{\"flightId\":5}");
        assertInstanceOf(FlightDeletedEvent.class, event);
        assertEquals(5L, ((FlightDeletedEvent) event).getFlightId());
    }
}
