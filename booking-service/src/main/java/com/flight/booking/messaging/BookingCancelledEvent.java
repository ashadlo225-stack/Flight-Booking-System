package com.flight.booking.messaging;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public class BookingCancelledEvent implements Serializable {

    private String eventType = "BOOKING_CANCELLED";
    private Long bookingId;
    private String bookingReference;
    private Long flightId;
    private String flightNumber;
    private String seatNumber;
    private Long userId;
    private String passengerName;
    private String passengerEmail;
    private String email;
    private BigDecimal fareAmount;
    private Integer refundPercentage;
    private BigDecimal refundAmount;
    private LocalDateTime cancellationTime;
    private LocalDateTime flightDepartureTime;
    private String cancellationStatus = "CANCELLED";
    private LocalDateTime timestamp;

    public BookingCancelledEvent() {
        this.timestamp = LocalDateTime.now();
    }

    public BookingCancelledEvent(Long bookingId, String bookingReference, Long flightId, String flightNumber,
                                 String seatNumber, Long userId, String passengerName, String passengerEmail,
                                 BigDecimal fareAmount, Integer refundPercentage, BigDecimal refundAmount,
                                 LocalDateTime cancellationTime, LocalDateTime flightDepartureTime) {
        this.bookingId = bookingId;
        this.bookingReference = bookingReference;
        this.flightId = flightId;
        this.flightNumber = flightNumber;
        this.seatNumber = seatNumber;
        this.userId = userId;
        this.passengerName = passengerName;
        this.passengerEmail = passengerEmail;
        this.email = passengerEmail;
        this.fareAmount = fareAmount;
        this.refundPercentage = refundPercentage;
        this.refundAmount = refundAmount;
        this.cancellationTime = cancellationTime;
        this.flightDepartureTime = flightDepartureTime;
        this.cancellationStatus = "CANCELLED";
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

    public String getSeatNumber() {
        return seatNumber;
    }

    public void setSeatNumber(String seatNumber) {
        this.seatNumber = seatNumber;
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

    public BigDecimal getFareAmount() {
        return fareAmount;
    }

    public void setFareAmount(BigDecimal fareAmount) {
        this.fareAmount = fareAmount;
    }

    public Integer getRefundPercentage() {
        return refundPercentage;
    }

    public void setRefundPercentage(Integer refundPercentage) {
        this.refundPercentage = refundPercentage;
    }

    public BigDecimal getRefundAmount() {
        return refundAmount;
    }

    public void setRefundAmount(BigDecimal refundAmount) {
        this.refundAmount = refundAmount;
    }

    public LocalDateTime getCancellationTime() {
        return cancellationTime;
    }

    public void setCancellationTime(LocalDateTime cancellationTime) {
        this.cancellationTime = cancellationTime;
    }

    public LocalDateTime getFlightDepartureTime() {
        return flightDepartureTime;
    }

    public void setFlightDepartureTime(LocalDateTime flightDepartureTime) {
        this.flightDepartureTime = flightDepartureTime;
    }

    public String getCancellationStatus() {
        return cancellationStatus;
    }

    public void setCancellationStatus(String cancellationStatus) {
        this.cancellationStatus = cancellationStatus;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(LocalDateTime timestamp) {
        this.timestamp = timestamp;
    }
}
