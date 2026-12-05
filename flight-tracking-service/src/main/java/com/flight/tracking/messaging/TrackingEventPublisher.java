package com.flight.tracking.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class TrackingEventPublisher {

    private static final Logger logger = LoggerFactory.getLogger(TrackingEventPublisher.class);

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Value("${flight.tracking.exchange:flight.tracking.exchange}")
    private String trackingExchange;

    @Value("${flight.tracking.location.key:flight.tracking.location.updated}")
    private String locationKey;

    @Value("${flight.tracking.delay.key:flight.tracking.delayed}")
    private String delayKey;

    @Value("${flight.tracking.gate.key:flight.tracking.gate.changed}")
    private String gateKey;

    @Value("${flight.tracking.depart.key:flight.tracking.departed}")
    private String departKey;

    @Value("${flight.tracking.land.key:flight.tracking.landed}")
    private String landKey;

    @Value("${flight.tracking.cancel.key:flight.tracking.cancelled}")
    private String cancelKey;

    public void publishLocationUpdated(FlightLocationUpdatedEvent event) {
        try {
            rabbitTemplate.convertAndSend(trackingExchange, locationKey, event);
            logger.info("Published live location event for flight: {}", event.getFlightNumber());
        } catch (Exception e) {
            logger.warn("Failed to publish location update event (RabbitMQ may be unavailable): {}", e.getMessage());
        }
    }

    public void publishFlightDelayed(FlightDelayedEvent event) {
        try {
            rabbitTemplate.convertAndSend(trackingExchange, delayKey, event);
            logger.info("Published FlightDelayedEvent for flight: {}", event.getFlightNumber());
        } catch (Exception e) {
            logger.warn("Failed to publish FlightDelayedEvent: {}", e.getMessage());
        }
    }

    public void publishGateChanged(FlightGateChangedEvent event) {
        try {
            rabbitTemplate.convertAndSend(trackingExchange, gateKey, event);
            logger.info("Published FlightGateChangedEvent for flight: {}", event.getFlightNumber());
        } catch (Exception e) {
            logger.warn("Failed to publish FlightGateChangedEvent: {}", e.getMessage());
        }
    }

    public void publishFlightDeparted(FlightDepartedEvent event) {
        try {
            rabbitTemplate.convertAndSend(trackingExchange, departKey, event);
            logger.info("Published FlightDepartedEvent for flight: {}", event.getFlightNumber());
        } catch (Exception e) {
            logger.warn("Failed to publish FlightDepartedEvent: {}", e.getMessage());
        }
    }

    public void publishFlightLanded(FlightLandedEvent event) {
        try {
            rabbitTemplate.convertAndSend(trackingExchange, landKey, event);
            logger.info("Published FlightLandedEvent for flight: {}", event.getFlightNumber());
        } catch (Exception e) {
            logger.warn("Failed to publish FlightLandedEvent: {}", e.getMessage());
        }
    }

    public void publishFlightCancelled(FlightCancelledEvent event) {
        try {
            rabbitTemplate.convertAndSend(trackingExchange, cancelKey, event);
            logger.info("Published FlightCancelledEvent for flight: {}", event.getFlightNumber());
        } catch (Exception e) {
            logger.warn("Failed to publish FlightCancelledEvent: {}", e.getMessage());
        }
    }
}
