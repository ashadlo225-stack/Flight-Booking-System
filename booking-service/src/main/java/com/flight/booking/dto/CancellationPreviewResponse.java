package com.flight.booking.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class CancellationPreviewResponse {

    private String bookingReference;
    private Long flightId;
    private String flightNumber;
    private LocalDateTime flightDepartureTime;
    private LocalDateTime currentTime;
    private double hoursRemaining;
    private String policyTier; // "75% Refund (≥ 24 hours before departure)", "30% Refund (5h–24h before departure)", "0% Refund (< 5 hours before departure)"
    private int refundPercentage;
    private BigDecimal eligibleAmount;
    private BigDecimal estimatedRefundAmount;
    private boolean eligibleForCancellation;
    private String message;

    public CancellationPreviewResponse() {
    }

    public CancellationPreviewResponse(String bookingReference, Long flightId, String flightNumber,
                                       LocalDateTime flightDepartureTime, LocalDateTime currentTime,
                                       double hoursRemaining, String policyTier, int refundPercentage,
                                       BigDecimal eligibleAmount, BigDecimal estimatedRefundAmount,
                                       boolean eligibleForCancellation, String message) {
        this.bookingReference = bookingReference;
        this.flightId = flightId;
        this.flightNumber = flightNumber;
        this.flightDepartureTime = flightDepartureTime;
        this.currentTime = currentTime;
        this.hoursRemaining = hoursRemaining;
        this.policyTier = policyTier;
        this.refundPercentage = refundPercentage;
        this.eligibleAmount = eligibleAmount;
        this.estimatedRefundAmount = estimatedRefundAmount;
        this.eligibleForCancellation = eligibleForCancellation;
        this.message = message;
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

    public LocalDateTime getFlightDepartureTime() {
        return flightDepartureTime;
    }

    public void setFlightDepartureTime(LocalDateTime flightDepartureTime) {
        this.flightDepartureTime = flightDepartureTime;
    }

    public LocalDateTime getCurrentTime() {
        return currentTime;
    }

    public void setCurrentTime(LocalDateTime currentTime) {
        this.currentTime = currentTime;
    }

    public double getHoursRemaining() {
        return hoursRemaining;
    }

    public void setHoursRemaining(double hoursRemaining) {
        this.hoursRemaining = hoursRemaining;
    }

    public String getPolicyTier() {
        return policyTier;
    }

    public void setPolicyTier(String policyTier) {
        this.policyTier = policyTier;
    }

    public int getRefundPercentage() {
        return refundPercentage;
    }

    public void setRefundPercentage(int refundPercentage) {
        this.refundPercentage = refundPercentage;
    }

    public BigDecimal getEligibleAmount() {
        return eligibleAmount;
    }

    public void setEligibleAmount(BigDecimal eligibleAmount) {
        this.eligibleAmount = eligibleAmount;
    }

    public BigDecimal getEstimatedRefundAmount() {
        return estimatedRefundAmount;
    }

    public void setEstimatedRefundAmount(BigDecimal estimatedRefundAmount) {
        this.estimatedRefundAmount = estimatedRefundAmount;
    }

    public boolean isEligibleForCancellation() {
        return eligibleForCancellation;
    }

    public void setEligibleForCancellation(boolean eligibleForCancellation) {
        this.eligibleForCancellation = eligibleForCancellation;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
