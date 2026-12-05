package com.flight.booking.dto;

public class SeatBookRequestDto {
    private Long bookingId;

    /**
     * Passenger the booking belongs to. Seat service uses it to refuse booking a
     * seat that is still held by a different passenger.
     */
    private Long userId;

    public SeatBookRequestDto() {}

    public SeatBookRequestDto(Long bookingId) {
        this.bookingId = bookingId;
    }

    public SeatBookRequestDto(Long bookingId, Long userId) {
        this.bookingId = bookingId;
        this.userId = userId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Long getBookingId() {
        return bookingId;
    }

    public void setBookingId(Long bookingId) {
        this.bookingId = bookingId;
    }
}
