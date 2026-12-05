package com.flight.tracking.messaging;

import java.io.Serializable;
import java.time.LocalDateTime;

public class FlightGateChangedEvent implements Serializable {

    private String eventId;
    private Long flightId;
    private String flightNumber;
    private String airline;
    private String origin;
    private String destination;
    private String oldGate;
    private String newGate;
    private String terminal;
    private LocalDateTime timestamp;

    public FlightGateChangedEvent() {
    }

    public FlightGateChangedEvent(String eventId, Long flightId, String flightNumber, String airline, String origin, String destination, String oldGate, String newGate, String terminal, LocalDateTime timestamp) {
        this.eventId = eventId;
        this.flightId = flightId;
        this.flightNumber = flightNumber;
        this.airline = airline;
        this.origin = origin;
        this.destination = destination;
        this.oldGate = oldGate;
        this.newGate = newGate;
        this.terminal = terminal;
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

    public String getOldGate() {
        return oldGate;
    }

    public void setOldGate(String oldGate) {
        this.oldGate = oldGate;
    }

    public String getNewGate() {
        return newGate;
    }

    public void setNewGate(String newGate) {
        this.newGate = newGate;
    }

    public String getTerminal() {
        return terminal;
    }

    public void setTerminal(String terminal) {
        this.terminal = terminal;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(LocalDateTime timestamp) {
        this.timestamp = timestamp;
    }
}
