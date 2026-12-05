package com.flight.booking.dto;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class BookingRequest {

    @NotNull(message = "User ID is required")
    private Long userId;

    @NotNull(message = "Flight ID is required")
    private Long flightId;

    // Multi-passenger booking support (1 to 5 passengers)
    private List<PassengerDto> passengers = new ArrayList<>();

    // Contact and single-passenger fallback fields
    private String passengerName;
    private String passengerEmail;
    private String passengerPhone;
    private LocalDate passengerDateOfBirth;
    private String passengerGender;
    private String seatNumber;
    private BigDecimal fareAmount;
    private String tripType = "ONE_WAY";
    private String parentBookingReference;
    private Integer segmentIndex = 0;
    private BigDecimal mealTotalAmount = BigDecimal.ZERO;

    public BookingRequest() {
    }

    public BookingRequest(Long userId, Long flightId, List<PassengerDto> passengers,
                          String passengerEmail, String passengerPhone) {
        this.userId = userId;
        this.flightId = flightId;
        this.passengers = passengers != null ? passengers : new ArrayList<>();
        this.passengerEmail = passengerEmail;
        this.passengerPhone = passengerPhone;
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

    public List<PassengerDto> getPassengers() {
        return passengers;
    }

    public void setPassengers(List<PassengerDto> passengers) {
        this.passengers = passengers != null ? passengers : new ArrayList<>();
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

    public String getTripType() {
        return tripType != null ? tripType : "ONE_WAY";
    }

    public void setTripType(String tripType) {
        this.tripType = tripType;
    }

    public String getParentBookingReference() {
        return parentBookingReference;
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
}
