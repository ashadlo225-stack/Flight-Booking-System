package com.flight.seat.dto;

import java.time.LocalDateTime;

public class SeatResponse {

    private Long id;
    private Long flightId;
    private String seatNumber;
    private String seatClass;
    private String status;
    private Long bookingId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** Passenger that owns the current hold (null when the seat is not held). */
    private Long heldBy;
    /** Server timestamp of the moment the hold was created. */
    private LocalDateTime heldAt;
    /** Server timestamp after which the hold is no longer valid. */
    private LocalDateTime expiresAt;
    /**
     * Seconds left before the hold expires, computed from server time. Clients use
     * this together with expiresAt instead of starting a fresh local countdown.
     */
    private Long holdSecondsRemaining;
    /** Server time the response was generated, so clients can account for clock skew. */
    private LocalDateTime serverTime;
    /** True when this seat is currently reserved by a hold that has not expired. */
    private Boolean holdActive;

    public SeatResponse() {
    }

    public SeatResponse(Long id, Long flightId, String seatNumber, String seatClass, String status,
                        Long bookingId, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.flightId = flightId;
        this.seatNumber = seatNumber;
        this.seatClass = seatClass;
        this.status = status;
        this.bookingId = bookingId;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public SeatResponse(Long id, Long flightId, String seatNumber, String seatClass, String status,
                        Long bookingId, LocalDateTime createdAt, LocalDateTime updatedAt,
                        Long heldBy, LocalDateTime heldAt, LocalDateTime expiresAt,
                        Long holdSecondsRemaining, LocalDateTime serverTime, Boolean holdActive) {
        this(id, flightId, seatNumber, seatClass, status, bookingId, createdAt, updatedAt);
        this.heldBy = heldBy;
        this.heldAt = heldAt;
        this.expiresAt = expiresAt;
        this.holdSecondsRemaining = holdSecondsRemaining;
        this.serverTime = serverTime;
        this.holdActive = holdActive;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getFlightId() {
        return flightId;
    }

    public void setFlightId(Long flightId) {
        this.flightId = flightId;
    }

    public String getSeatNumber() {
        return seatNumber;
    }

    public void setSeatNumber(String seatNumber) {
        this.seatNumber = seatNumber;
    }

    public String getSeatClass() {
        return seatClass;
    }

    public void setSeatClass(String seatClass) {
        this.seatClass = seatClass;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Long getBookingId() {
        return bookingId;
    }

    public void setBookingId(Long bookingId) {
        this.bookingId = bookingId;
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

    public Long getHeldBy() {
        return heldBy;
    }

    public void setHeldBy(Long heldBy) {
        this.heldBy = heldBy;
    }

    public LocalDateTime getHeldAt() {
        return heldAt;
    }

    public void setHeldAt(LocalDateTime heldAt) {
        this.heldAt = heldAt;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(LocalDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Long getHoldSecondsRemaining() {
        return holdSecondsRemaining;
    }

    public void setHoldSecondsRemaining(Long holdSecondsRemaining) {
        this.holdSecondsRemaining = holdSecondsRemaining;
    }

    public LocalDateTime getServerTime() {
        return serverTime;
    }

    public void setServerTime(LocalDateTime serverTime) {
        this.serverTime = serverTime;
    }

    public Boolean getHoldActive() {
        return holdActive;
    }

    public void setHoldActive(Boolean holdActive) {
        this.holdActive = holdActive;
    }
}
