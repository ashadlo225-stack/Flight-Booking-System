package com.flight.booking.messaging;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Published only after booking-service has successfully moved a confirmed booking
 * to its new flight. Carries the recipient and both itineraries so the notification
 * service can produce an accurate schedule-change email without trusting the browser.
 */
public class BookingRescheduledEvent implements Serializable {

    private String eventType = "FLIGHT_RESCHEDULED";
    private String eventId = UUID.randomUUID().toString();
    private Long bookingId;
    private String bookingReference;
    private Long userId;
    private String passengerName;
    private String passengerEmail;
    private String email;
    private String seatNumber;
    private Long oldFlightId;
    private String oldFlightNumber;
    private LocalDate oldDepartureDate;
    private LocalTime oldDepartureTime;
    private Long newFlightId;
    private String newFlightNumber;
    private LocalDate newDepartureDate;
    private LocalTime newDepartureTime;
    private String source;
    private String destination;
    private LocalDateTime rescheduledAt;

    public BookingRescheduledEvent() {
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getEventId() {
        return eventId;
    }

    public void setEventId(String eventId) {
        this.eventId = eventId;
    }

    public Long getBookingId() {
        return bookingId;
    }

    public void setBookingId(Long bookingId) {
        this.bookingId = bookingId;
    }

    public String getBookingReference() {
        return bookingReference;
    }

    public void setBookingReference(String bookingReference) {
        this.bookingReference = bookingReference;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getPassengerName() {
        return passengerName;
    }

    public void setPassengerName(String passengerName) {
        this.passengerName = passengerName;
    }

    public String getPassengerEmail() {
        return passengerEmail;
    }

    public void setPassengerEmail(String passengerEmail) {
        this.passengerEmail = passengerEmail;
        this.email = passengerEmail;
    }

    public String getEmail() {
        return email != null ? email : passengerEmail;
    }

    public void setEmail(String email) {
        this.email = email;
        this.passengerEmail = email;
    }

    public String getSeatNumber() {
        return seatNumber;
    }

    public void setSeatNumber(String seatNumber) {
        this.seatNumber = seatNumber;
    }

    public Long getOldFlightId() {
        return oldFlightId;
    }

    public void setOldFlightId(Long oldFlightId) {
        this.oldFlightId = oldFlightId;
    }

    public String getOldFlightNumber() {
        return oldFlightNumber;
    }

    public void setOldFlightNumber(String oldFlightNumber) {
        this.oldFlightNumber = oldFlightNumber;
    }

    public LocalDate getOldDepartureDate() {
        return oldDepartureDate;
    }

    public void setOldDepartureDate(LocalDate oldDepartureDate) {
        this.oldDepartureDate = oldDepartureDate;
    }

    public LocalTime getOldDepartureTime() {
        return oldDepartureTime;
    }

    public void setOldDepartureTime(LocalTime oldDepartureTime) {
        this.oldDepartureTime = oldDepartureTime;
    }

    public Long getNewFlightId() {
        return newFlightId;
    }

    public void setNewFlightId(Long newFlightId) {
        this.newFlightId = newFlightId;
    }

    public String getNewFlightNumber() {
        return newFlightNumber;
    }

    public void setNewFlightNumber(String newFlightNumber) {
        this.newFlightNumber = newFlightNumber;
    }

    public LocalDate getNewDepartureDate() {
        return newDepartureDate;
    }

    public void setNewDepartureDate(LocalDate newDepartureDate) {
        this.newDepartureDate = newDepartureDate;
    }

    public LocalTime getNewDepartureTime() {
        return newDepartureTime;
    }

    public void setNewDepartureTime(LocalTime newDepartureTime) {
        this.newDepartureTime = newDepartureTime;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public LocalDateTime getRescheduledAt() {
        return rescheduledAt;
    }

    public void setRescheduledAt(LocalDateTime rescheduledAt) {
        this.rescheduledAt = rescheduledAt;
    }
}
