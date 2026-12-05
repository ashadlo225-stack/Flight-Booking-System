package com.flight.seat.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Subset of flight-service's FlightCreatedEvent. Unknown fields are ignored so a
 * future event extension cannot stop seat provisioning.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class FlightCreatedEvent {

    private Long flightId;
    private String flightNumber;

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
}
