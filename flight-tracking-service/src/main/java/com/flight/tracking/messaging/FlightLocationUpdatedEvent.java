package com.flight.tracking.messaging;

import java.io.Serializable;
import java.time.LocalDateTime;

public class FlightLocationUpdatedEvent implements Serializable {

    private String eventId;
    private Long flightId;
    private String flightNumber;
    private Double latitude;
    private Double longitude;
    private Integer altitude;
    private Integer speed;
    private Integer heading;
    private LocalDateTime timestamp;

    public FlightLocationUpdatedEvent() {
    }

    public FlightLocationUpdatedEvent(String eventId, Long flightId, String flightNumber, Double latitude, Double longitude, Integer altitude, Integer speed, Integer heading, LocalDateTime timestamp) {
        this.eventId = eventId;
        this.flightId = flightId;
        this.flightNumber = flightNumber;
        this.latitude = latitude;
        this.longitude = longitude;
        this.altitude = altitude;
        this.speed = speed;
        this.heading = heading;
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

    public Double getLatitude() {
        return latitude;
    }

    public void setLatitude(Double latitude) {
        this.latitude = latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public void setLongitude(Double longitude) {
        this.longitude = longitude;
    }

    public Integer getAltitude() {
        return altitude;
    }

    public void setAltitude(Integer altitude) {
        this.altitude = altitude;
    }

    public Integer getSpeed() {
        return speed;
    }

    public void setSpeed(Integer speed) {
        this.speed = speed;
    }

    public Integer getHeading() {
        return heading;
    }

    public void setHeading(Integer heading) {
        this.heading = heading;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(LocalDateTime timestamp) {
        this.timestamp = timestamp;
    }
}
