package com.flight.booking.dto;

import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;
import java.time.LocalDate;

public class PassengerDto {

    private Long id;

    @NotBlank(message = "Passenger full name is required")
    private String fullName;

    private LocalDate dateOfBirth;

    private Integer age;

    private String gender;

    private String travelClass = "ECONOMY"; // ECONOMY, PREMIUM_ECONOMY, BUSINESS, FIRST

    @NotBlank(message = "Seat number is required")
    private String seatNumber;

    private BigDecimal fareAmount;

    private String ticketNumber;

    private String passengerStatus = "ACTIVE"; // ACTIVE, CANCEL_REQUESTED, CANCELLED

    private Long mealOptionId;
    private String mealName;
    private String mealCategory;
    private BigDecimal mealPrice = BigDecimal.ZERO;
    private String dietaryPreference;
    private Integer segmentIndex = 0;

    public PassengerDto() {
    }

    public PassengerDto(Long id, String fullName, LocalDate dateOfBirth, Integer age, String gender,
                        String travelClass, String seatNumber, BigDecimal fareAmount, String ticketNumber,
                        String passengerStatus) {
        this.id = id;
        this.fullName = fullName;
        this.dateOfBirth = dateOfBirth;
        this.age = age;
        this.gender = gender;
        this.travelClass = travelClass != null ? travelClass.toUpperCase() : "ECONOMY";
        this.seatNumber = seatNumber;
        this.fareAmount = fareAmount;
        this.ticketNumber = ticketNumber;
        this.passengerStatus = passengerStatus != null ? passengerStatus : "ACTIVE";
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public void setDateOfBirth(LocalDate dateOfBirth) {
        this.dateOfBirth = dateOfBirth;
    }

    public Integer getAge() {
        return age;
    }

    public void setAge(Integer age) {
        this.age = age;
    }

    public String getGender() {
        return gender;
    }

    public void setGender(String gender) {
        this.gender = gender;
    }

    public String getTravelClass() {
        return travelClass;
    }

    public void setTravelClass(String travelClass) {
        this.travelClass = travelClass != null ? travelClass.toUpperCase() : "ECONOMY";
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

    public String getTicketNumber() {
        return ticketNumber;
    }

    public void setTicketNumber(String ticketNumber) {
        this.ticketNumber = ticketNumber;
    }

    public String getPassengerStatus() {
        return passengerStatus;
    }

    public void setPassengerStatus(String passengerStatus) {
        this.passengerStatus = passengerStatus;
    }

    public Long getMealOptionId() {
        return mealOptionId;
    }

    public void setMealOptionId(Long mealOptionId) {
        this.mealOptionId = mealOptionId;
    }

    public String getMealName() {
        return mealName;
    }

    public void setMealName(String mealName) {
        this.mealName = mealName;
    }

    public String getMealCategory() {
        return mealCategory;
    }

    public void setMealCategory(String mealCategory) {
        this.mealCategory = mealCategory;
    }

    public BigDecimal getMealPrice() {
        return mealPrice != null ? mealPrice : BigDecimal.ZERO;
    }

    public void setMealPrice(BigDecimal mealPrice) {
        this.mealPrice = mealPrice;
    }

    public String getDietaryPreference() {
        return dietaryPreference;
    }

    public void setDietaryPreference(String dietaryPreference) {
        this.dietaryPreference = dietaryPreference;
    }

    public Integer getSegmentIndex() {
        return segmentIndex != null ? segmentIndex : 0;
    }

    public void setSegmentIndex(Integer segmentIndex) {
        this.segmentIndex = segmentIndex;
    }
}
