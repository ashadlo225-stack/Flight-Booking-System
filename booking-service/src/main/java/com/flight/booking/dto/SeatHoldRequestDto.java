package com.flight.booking.dto;

/** Passenger that is acquiring the short-lived hold on a seat. */
public class SeatHoldRequestDto {

    private Long userId;

    public SeatHoldRequestDto() {
    }

    public SeatHoldRequestDto(Long userId) {
        this.userId = userId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }
}
