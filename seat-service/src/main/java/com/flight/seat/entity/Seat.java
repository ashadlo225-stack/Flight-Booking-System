package com.flight.seat.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "seats", uniqueConstraints = {
        @UniqueConstraint(name = "uk_seat_flight_number", columnNames = {"flight_id", "seat_number"})
})
public class Seat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "flight_id", nullable = false)
    private Long flightId;

    @Column(name = "seat_number", nullable = false, length = 20)
    private String seatNumber;

    @Column(name = "seat_class", nullable = false, length = 50)
    private String seatClass = "ECONOMY"; // ECONOMY, PREMIUM_ECONOMY, BUSINESS, FIRST

    @Column(nullable = false, length = 50)
    private String status = "AVAILABLE"; // AVAILABLE, HELD, BOOKED, CHECKED_IN

    @Column(name = "booking_id")
    private Long bookingId;

    /**
     * Passenger (user id) that owns the current hold, if the seat is HELD.
     */
    @Column(name = "held_by")
    private Long heldBy;

    /**
     * Server timestamp of the moment the hold was created.
     */
    @Column(name = "held_at")
    private LocalDateTime heldAt;

    /**
     * Server timestamp after which the hold is no longer valid. A seat whose
     * hold has expired is treated as AVAILABLE by every seat service operation,
     * even before a background cleanup task has run.
     */
    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public Seat() {
    }

    public Seat(Long id, Long flightId, String seatNumber, String seatClass, String status, Long bookingId) {
        this.id = id;
        this.flightId = flightId;
        this.seatNumber = seatNumber;
        this.seatClass = seatClass;
        this.status = status;
        this.bookingId = bookingId;
    }

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * True when this seat currently carries a hold that has not expired yet.
     */
    public boolean hasActiveHold(LocalDateTime now) {
        return "HELD".equalsIgnoreCase(status)
                && expiresAt != null
                && now != null
                && expiresAt.isAfter(now);
    }

    /**
     * True when the hold on this seat is over and the seat must be released.
     *
     * <p>That is the case when the two minute window has elapsed, and also when a
     * seat is marked HELD without any expiry timestamp: such a row is a leftover of
     * the old indefinite hold and would otherwise block the seat for ever.
     */
    public boolean hasExpiredHold(LocalDateTime now) {
        if (!"HELD".equalsIgnoreCase(status)) {
            return false;
        }
        if (expiresAt == null) {
            return true;
        }
        return now != null && !expiresAt.isAfter(now);
    }

    /**
     * Clears every hold related field, leaving the seat free for another passenger.
     */
    public void clearHold() {
        this.heldBy = null;
        this.heldAt = null;
        this.expiresAt = null;
    }

    // Getters and Setters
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

    @Override
    public String toString() {
        return "Seat{" +
                "id=" + id +
                ", flightId=" + flightId +
                ", seatNumber='" + seatNumber + '\'' +
                ", seatClass='" + seatClass + '\'' +
                ", status='" + status + '\'' +
                ", bookingId=" + bookingId +
                ", heldBy=" + heldBy +
                ", heldAt=" + heldAt +
                ", expiresAt=" + expiresAt +
                '}';
    }
}
