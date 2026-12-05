package com.flight.seat.dto;

import jakarta.validation.constraints.NotNull;

public class SeatBookRequest {

    @NotNull(message = "Booking ID is required")
    private Long bookingId;

    /**
     * Optional passenger (user) the booking belongs to. When supplied, booking is
     * rejected if the seat is currently held by a different passenger.
     */
    private Long userId;

    public SeatBookRequest() {
    }

    public SeatBookRequest(Long bookingId) {
        this.bookingId = bookingId;
    }

    public SeatBookRequest(Long bookingId, Long userId) {
        this.bookingId = bookingId;
        this.userId = userId;
    }

    public Long getBookingId() {
        return bookingId;
    }

    public void setBookingId(Long bookingId) {
        this.bookingId = bookingId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }
}
