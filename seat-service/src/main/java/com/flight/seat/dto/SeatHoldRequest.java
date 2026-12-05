package com.flight.seat.dto;

public class SeatHoldRequest {

    private Long userId;

    /**
     * Accepted for backwards compatibility with existing clients but ignored: the
     * hold duration is fixed server side (see SeatServiceImpl.HOLD_DURATION_MINUTES)
     * so a caller cannot extend or shorten a hold.
     */
    private Integer holdDurationMinutes;

    public SeatHoldRequest() {
    }

    public SeatHoldRequest(Long userId) {
        this.userId = userId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Integer getHoldDurationMinutes() {
        return holdDurationMinutes;
    }

    public void setHoldDurationMinutes(Integer holdDurationMinutes) {
        this.holdDurationMinutes = holdDurationMinutes;
    }
}
