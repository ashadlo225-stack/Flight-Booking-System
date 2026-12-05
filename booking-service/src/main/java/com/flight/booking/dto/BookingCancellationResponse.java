package com.flight.booking.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class BookingCancellationResponse {

    private String bookingReference;
    private String status;
    private BigDecimal originalAmount;
    private Integer refundPercentage;
    private BigDecimal refundAmount;
    private LocalDateTime cancellationTime;
    private LocalDateTime flightDepartureTime;

    public BookingCancellationResponse() {
    }

    public BookingCancellationResponse(String bookingReference, String status, BigDecimal originalAmount,
                                       Integer refundPercentage, BigDecimal refundAmount,
                                       LocalDateTime cancellationTime, LocalDateTime flightDepartureTime) {
        this.bookingReference = bookingReference;
        this.status = status;
        this.originalAmount = originalAmount;
        this.refundPercentage = refundPercentage;
        this.refundAmount = refundAmount;
        this.cancellationTime = cancellationTime;
        this.flightDepartureTime = flightDepartureTime;
    }

    public String getBookingReference() {
        return bookingReference;
    }

    public void setBookingReference(String bookingReference) {
        this.bookingReference = bookingReference;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public BigDecimal getOriginalAmount() {
        return originalAmount;
    }

    public void setOriginalAmount(BigDecimal originalAmount) {
        this.originalAmount = originalAmount;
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
}
