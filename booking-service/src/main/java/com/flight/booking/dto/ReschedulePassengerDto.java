package com.flight.booking.dto;

public class ReschedulePassengerDto {

    private Long passengerId;
    private String fullName;
    private String seatNumber;

    public ReschedulePassengerDto() {
    }

    public ReschedulePassengerDto(Long passengerId, String fullName, String seatNumber) {
        this.passengerId = passengerId;
        this.fullName = fullName;
        this.seatNumber = seatNumber;
    }

    public Long getPassengerId() {
        return passengerId;
    }

    public void setPassengerId(Long passengerId) {
        this.passengerId = passengerId;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getSeatNumber() {
        return seatNumber;
    }

    public void setSeatNumber(String seatNumber) {
        this.seatNumber = seatNumber;
    }
}
