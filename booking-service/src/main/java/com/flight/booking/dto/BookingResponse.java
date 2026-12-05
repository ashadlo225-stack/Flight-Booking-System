package com.flight.booking.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class BookingResponse {

    private Long id;
    private String bookingReference;
    private Long userId;
    private Long flightId;
    private String flightNumber;
    private String source;
    private String destination;
    private LocalDate departureDate;
    private LocalDateTime departureDateTime;

    private String passengerName;
    private String passengerEmail;
    private String passengerPhone;
    private LocalDate passengerDateOfBirth;
    private String passengerGender;
    private String seatNumber;
    private BigDecimal fareAmount;
    private String bookingStatus;
    private String paymentStatus;
    private String checkInStatus;

    // Multi-passenger details
    private List<PassengerDto> passengers = new ArrayList<>();

    // Multi-step Cancellation & Locked Refund Audit Details
    private String cancellationStatus;
    private LocalDateTime cancellationRequestedAt;
    private Double hoursBeforeDepartureAtRequest;
    private String appliedRefundPolicy;
    private Integer refundPercentage;
    private BigDecimal eligibleRefundAmount;
    private BigDecimal calculatedRefundAmount;
    private String supportReviewedBy;
    private LocalDateTime supportReviewedAt;
    private String supportRemarks;
    private String adminReviewedBy;
    private LocalDateTime adminReviewedAt;
    private String adminRemarks;
    private String refundTransactionRef;
    private LocalDateTime refundCompletedAt;

    private Boolean isRescheduled = false;
    private LocalDateTime rescheduledAt;
    private Long originalFlightId;

    private String tripType = "ONE_WAY";
    private String parentBookingReference;
    private Integer segmentIndex = 0;
    private BigDecimal mealTotalAmount = BigDecimal.ZERO;
    private BigDecimal totalAmount;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public BookingResponse() {
    }

    public BookingResponse(Long id, String bookingReference, Long userId, Long flightId, String passengerName,
                           String passengerEmail, String passengerPhone, LocalDate passengerDateOfBirth,
                           String passengerGender, String seatNumber, BigDecimal fareAmount, String bookingStatus,
                           String paymentStatus, String checkInStatus, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.bookingReference = bookingReference;
        this.userId = userId;
        this.flightId = flightId;
        this.passengerName = passengerName;
        this.passengerEmail = passengerEmail;
        this.passengerPhone = passengerPhone;
        this.passengerDateOfBirth = passengerDateOfBirth;
        this.passengerGender = passengerGender;
        this.seatNumber = seatNumber;
        this.fareAmount = fareAmount;
        this.bookingStatus = bookingStatus;
        this.paymentStatus = paymentStatus;
        this.checkInStatus = checkInStatus;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public LocalDateTime getDepartureDateTime() {
        return departureDateTime;
    }

    public void setDepartureDateTime(LocalDateTime departureDateTime) {
        this.departureDateTime = departureDateTime;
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
    }

    public String getPassengerPhone() {
        return passengerPhone;
    }

    public void setPassengerPhone(String passengerPhone) {
        this.passengerPhone = passengerPhone;
    }

    public LocalDate getPassengerDateOfBirth() {
        return passengerDateOfBirth;
    }

    public void setPassengerDateOfBirth(LocalDate passengerDateOfBirth) {
        this.passengerDateOfBirth = passengerDateOfBirth;
    }

    public String getPassengerGender() {
        return passengerGender;
    }

    public void setPassengerGender(String passengerGender) {
        this.passengerGender = passengerGender;
    }

    public String getSeatNumber() {
        return seatNumber;
    }

    public void setSeatNumber(String seatNumber) {
        this.seatNumber = seatNumber;
    }

    public BigDecimal getFareAmount() {
        return fareAmount;
    }

    public void setFareAmount(BigDecimal fareAmount) {
        this.fareAmount = fareAmount;
    }

    public String getBookingStatus() {
        return bookingStatus;
    }

    public void setBookingStatus(String bookingStatus) {
        this.bookingStatus = bookingStatus;
    }

    public String getPaymentStatus() {
        return paymentStatus;
    }

    public void setPaymentStatus(String paymentStatus) {
        this.paymentStatus = paymentStatus;
    }

    public String getCheckInStatus() {
        return checkInStatus;
    }

    public void setCheckInStatus(String checkInStatus) {
        this.checkInStatus = checkInStatus;
    }

    public List<PassengerDto> getPassengers() {
        return passengers;
    }

    public void setPassengers(List<PassengerDto> passengers) {
        this.passengers = passengers != null ? passengers : new ArrayList<>();
    }

    public String getCancellationStatus() {
        return cancellationStatus;
    }

    public void setCancellationStatus(String cancellationStatus) {
        this.cancellationStatus = cancellationStatus;
    }

    public LocalDateTime getCancellationRequestedAt() {
        return cancellationRequestedAt;
    }

    public void setCancellationRequestedAt(LocalDateTime cancellationRequestedAt) {
        this.cancellationRequestedAt = cancellationRequestedAt;
    }

    public Double getHoursBeforeDepartureAtRequest() {
        return hoursBeforeDepartureAtRequest;
    }

    public void setHoursBeforeDepartureAtRequest(Double hoursBeforeDepartureAtRequest) {
        this.hoursBeforeDepartureAtRequest = hoursBeforeDepartureAtRequest;
    }

    public String getAppliedRefundPolicy() {
        return appliedRefundPolicy;
    }

    public void setAppliedRefundPolicy(String appliedRefundPolicy) {
        this.appliedRefundPolicy = appliedRefundPolicy;
    }

    public Integer getRefundPercentage() {
        return refundPercentage;
    }

    public void setRefundPercentage(Integer refundPercentage) {
        this.refundPercentage = refundPercentage;
    }

    public BigDecimal getEligibleRefundAmount() {
        return eligibleRefundAmount;
    }

    public void setEligibleRefundAmount(BigDecimal eligibleRefundAmount) {
        this.eligibleRefundAmount = eligibleRefundAmount;
    }

    public BigDecimal getCalculatedRefundAmount() {
        return calculatedRefundAmount;
    }

    public void setCalculatedRefundAmount(BigDecimal calculatedRefundAmount) {
        this.calculatedRefundAmount = calculatedRefundAmount;
    }

    public String getSupportReviewedBy() {
        return supportReviewedBy;
    }

    public void setSupportReviewedBy(String supportReviewedBy) {
        this.supportReviewedBy = supportReviewedBy;
    }

    public LocalDateTime getSupportReviewedAt() {
        return supportReviewedAt;
    }

    public void setSupportReviewedAt(LocalDateTime supportReviewedAt) {
        this.supportReviewedAt = supportReviewedAt;
    }

    public String getSupportRemarks() {
        return supportRemarks;
    }

    public void setSupportRemarks(String supportRemarks) {
        this.supportRemarks = supportRemarks;
    }

    public String getAdminReviewedBy() {
        return adminReviewedBy;
    }

    public void setAdminReviewedBy(String adminReviewedBy) {
        this.adminReviewedBy = adminReviewedBy;
    }

    public LocalDateTime getAdminReviewedAt() {
        return adminReviewedAt;
    }

    public void setAdminReviewedAt(LocalDateTime adminReviewedAt) {
        this.adminReviewedAt = adminReviewedAt;
    }

    public String getAdminRemarks() {
        return adminRemarks;
    }

    public void setAdminRemarks(String adminRemarks) {
        this.adminRemarks = adminRemarks;
    }

    public String getRefundTransactionRef() {
        return refundTransactionRef;
    }

    public void setRefundTransactionRef(String refundTransactionRef) {
        this.refundTransactionRef = refundTransactionRef;
    }

    public LocalDateTime getRefundCompletedAt() {
        return refundCompletedAt;
    }

    public void setRefundCompletedAt(LocalDateTime refundCompletedAt) {
        this.refundCompletedAt = refundCompletedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Boolean getIsRescheduled() {
        return isRescheduled;
    }

    public void setIsRescheduled(Boolean isRescheduled) {
        this.isRescheduled = isRescheduled;
    }

    public Boolean isRescheduled() {
        return isRescheduled;
    }

    public void setRescheduled(Boolean rescheduled) {
        this.isRescheduled = rescheduled;
    }

    public LocalDateTime getRescheduledAt() {
        return rescheduledAt;
    }

    public void setRescheduledAt(LocalDateTime rescheduledAt) {
        this.rescheduledAt = rescheduledAt;
    }

    public Long getOriginalFlightId() {
        return originalFlightId;
    }

    public void setOriginalFlightId(Long originalFlightId) {
        this.originalFlightId = originalFlightId;
    }

    public String getTripType() {
        return tripType != null ? tripType : "ONE_WAY";
    }

    public void setTripType(String tripType) {
        this.tripType = tripType;
    }

    public String getParentBookingReference() {
        return parentBookingReference != null ? parentBookingReference : bookingReference;
    }

    public void setParentBookingReference(String parentBookingReference) {
        this.parentBookingReference = parentBookingReference;
    }

    public Integer getSegmentIndex() {
        return segmentIndex != null ? segmentIndex : 0;
    }

    public void setSegmentIndex(Integer segmentIndex) {
        this.segmentIndex = segmentIndex;
    }

    public BigDecimal getMealTotalAmount() {
        return mealTotalAmount != null ? mealTotalAmount : BigDecimal.ZERO;
    }

    public void setMealTotalAmount(BigDecimal mealTotalAmount) {
        this.mealTotalAmount = mealTotalAmount;
    }

    public BigDecimal getTotalAmount() {
        if (totalAmount != null) return totalAmount;
        BigDecimal base = fareAmount != null ? fareAmount : BigDecimal.ZERO;
        BigDecimal meals = mealTotalAmount != null ? mealTotalAmount : BigDecimal.ZERO;
        return base.add(meals);
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = totalAmount;
    }
}
