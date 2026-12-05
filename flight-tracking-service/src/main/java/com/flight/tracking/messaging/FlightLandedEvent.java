package com.flight.tracking.messaging;

import java.io.Serializable;
import java.time.LocalDateTime;

public class FlightLandedEvent implements Serializable {

    private String eventId;
    private Long flightId;
    private String flightNumber;
    private String airline;
    private String origin;
    private String destination;
    private String gate;
    private LocalDateTime actualArrivalTime;
    private LocalDateTime timestamp;

    public FlightLandedEvent() {
    }

    public FlightLandedEvent(String eventId, Long flightId, String flightNumber, String airline, String origin, String destination, String gate, LocalDateTime actualArrivalTime, LocalDateTime timestamp) {
        this.eventId = eventId;
        this.flightId = flightId;
        this.flightNumber = flightNumber;
        this.airline = airline;
        this.origin = origin;
        this.destination = destination;
        this.gate = gate;
        this.actualArrivalTime = actualArrivalTime;
        this.timestamp = timestamp != null ? timestamp : LocalDateTime.now();
    }

    public String getEventId() {
        return eventId;
    }

    public void setEventId(String eventId) {
        this.eventId = eventId;
    }

    public Long getFlightId() {
        return flightId;
    }

    public void setFlightId(Long flightId) {
        this.flightId = flightId;
    }

    public String getFlightNumber() {
        return flightNumber;
    }

    public void setFlightNumber(String flightNumber) {
        this.flightNumber = flightNumber;
    }

    public String getAirline() {
        return airline;
    }

    public void setAirline(String airline) {
        this.airline = airline;
    }

    public String getOrigin() {
        return origin;
    }

    public void setOrigin(String origin) {
        this.origin = origin;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public String getGate() {
        return gate;
    }

    public void setGate(String gate) {
        this.gate = gate;
    }

    public LocalDateTime getActualArrivalTime() {
        return actualArrivalTime;
    }

    public void setActualArrivalTime(LocalDateTime actualArrivalTime) {
        this.actualArrivalTime = actualArrivalTime;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(LocalDateTime timestamp) {
        this.timestamp = timestamp;
    }
}
