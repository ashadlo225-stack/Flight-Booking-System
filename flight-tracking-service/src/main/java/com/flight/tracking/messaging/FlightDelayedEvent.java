package com.flight.tracking.messaging;

import java.io.Serializable;
import java.time.LocalDateTime;

public class FlightDelayedEvent implements Serializable {

    private String eventId;
    private Long flightId;
    private String flightNumber;
    private String airline;
    private String origin;
    private String destination;
    private Integer delayMinutes;
    private String delayReason;
    private LocalDateTime newDepartureTime;
    private LocalDateTime timestamp;

    public FlightDelayedEvent() {
    }

    public FlightDelayedEvent(String eventId, Long flightId, String flightNumber, String airline, String origin, String destination, Integer delayMinutes, String delayReason, LocalDateTime newDepartureTime, LocalDateTime timestamp) {
        this.eventId = eventId;
        this.flightId = flightId;
        this.flightNumber = flightNumber;
        this.airline = airline;
        this.origin = origin;
        this.destination = destination;
        this.delayMinutes = delayMinutes;
        this.delayReason = delayReason;
        this.newDepartureTime = newDepartureTime;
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

    public Integer getDelayMinutes() {
        return delayMinutes;
    }

    public void setDelayMinutes(Integer delayMinutes) {
        this.delayMinutes = delayMinutes;
    }

    public String getDelayReason() {
        return delayReason;
    }

    public void setDelayReason(String delayReason) {
        this.delayReason = delayReason;
    }

    public LocalDateTime getNewDepartureTime() {
        return newDepartureTime;
    }

    public void setNewDepartureTime(LocalDateTime newDepartureTime) {
        this.newDepartureTime = newDepartureTime;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(LocalDateTime timestamp) {
        this.timestamp = timestamp;
    }
}
