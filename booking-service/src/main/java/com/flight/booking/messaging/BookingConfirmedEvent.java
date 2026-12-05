package com.flight.booking.messaging;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

public class BookingConfirmedEvent implements Serializable {

    private String eventType = "BOOKING_CONFIRMED";
    private Long bookingId;
    private String bookingReference;
    private Long userId;
    private Long flightId;
    private String flightNumber;
    private String source;
    private String destination;
    private LocalDate departureDate;
    private LocalTime departureTime;
    private String passengerName;
    private String passengerEmail;
    private String email;
    private String seatNumber;
    private BigDecimal amount;
    private BigDecimal fareAmount;
    private List<Map<String, Object>> passengers;
    private Long paymentId;
    private String bookingStatus = "CONFIRMED";
    private LocalDateTime timestamp;

    public BookingConfirmedEvent() {
        this.timestamp = LocalDateTime.now();
    }

    public BookingConfirmedEvent(Long bookingId, String bookingReference, Long userId, Long flightId,
                                 String flightNumber, String source, String destination,
                                 LocalDate departureDate, LocalTime departureTime,
                                 String passengerName, String passengerEmail, String seatNumber,
                                 BigDecimal fareAmount, Long paymentId) {
        this.bookingId = bookingId;
        this.bookingReference = bookingReference;
        this.userId = userId;
        this.flightId = flightId;
        this.flightNumber = flightNumber;
        this.source = source;
        this.destination = destination;
        this.departureDate = departureDate;
        this.departureTime = departureTime;
        this.passengerName = passengerName;
        this.passengerEmail = passengerEmail;
        this.email = passengerEmail;
        this.seatNumber = seatNumber;
        this.amount = fareAmount;
        this.fareAmount = fareAmount;
        this.paymentId = paymentId;
        this.bookingStatus = "CONFIRMED";
        this.timestamp = LocalDateTime.now();
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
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

    public LocalDate getDepartureDate() {
        return departureDate;
    }

    public void setDepartureDate(LocalDate departureDate) {
        this.departureDate = departureDate;
    }

    public LocalTime getDepartureTime() {
        return departureTime;
    }

    public void setDepartureTime(LocalTime departureTime) {
        this.departureTime = departureTime;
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

    public BigDecimal getAmount() {
        return amount != null ? amount : fareAmount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
        this.fareAmount = amount;
    }

    public BigDecimal getFareAmount() {
        return fareAmount;
    }

    public void setFareAmount(BigDecimal fareAmount) {
        this.fareAmount = fareAmount;
        this.amount = fareAmount;
    }

    public List<Map<String, Object>> getPassengers() {
        return passengers;
    }

    public void setPassengers(List<Map<String, Object>> passengers) {
        this.passengers = passengers;
    }

    public Long getPaymentId() {
        return paymentId;
    }

    public void setPaymentId(Long paymentId) {
        this.paymentId = paymentId;
    }

    public String getBookingStatus() {
        return bookingStatus;
    }

    public void setBookingStatus(String bookingStatus) {
        this.bookingStatus = bookingStatus;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(LocalDateTime timestamp) {
        this.timestamp = timestamp;
    }
}
