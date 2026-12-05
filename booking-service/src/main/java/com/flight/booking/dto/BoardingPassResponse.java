package com.flight.booking.dto;

import java.time.LocalDateTime;

/**
 * The authoritative boarding-pass view of a booking.
 *
 * <p>The booking record is the single source of truth. A pass returned by this endpoint is
 * only {@code VALID} while the booking is confirmed and paid. Cancelled bookings produce a
 * {@code CANCELLED} pass that is explicitly not valid for travel, and a pass issued before a
 * reschedule is rejected as {@code SUPERSEDED} because its version no longer matches.</p>
 */
public class BoardingPassResponse {

    public static final String STATE_VALID = "VALID";
    public static final String STATE_CANCELLED = "CANCELLED";
    public static final String STATE_SUPERSEDED = "SUPERSEDED";
    public static final String STATE_NOT_ELIGIBLE = "NOT_ELIGIBLE";

    private String bookingReference;
    private Long bookingId;
    private String boardingPassState;
    private boolean eligibleForBoarding;
    private String reason;

    /** Identifies this exact pass issue; changes whenever the booking is rescheduled. */
    private String boardingPassId;
    private String verificationToken;
    private LocalDateTime issuedAt;

    private BookingResponse booking;

    public BoardingPassResponse() {
    }

    public BoardingPassResponse(String bookingReference, Long bookingId, String boardingPassState,
                                boolean eligibleForBoarding, String reason, String boardingPassId,
                                String verificationToken, LocalDateTime issuedAt, BookingResponse booking) {
        this.bookingReference = bookingReference;
        this.bookingId = bookingId;
        this.boardingPassState = boardingPassState;
        this.eligibleForBoarding = eligibleForBoarding;
        this.reason = reason;
        this.boardingPassId = boardingPassId;
        this.verificationToken = verificationToken;
        this.issuedAt = issuedAt;
        this.booking = booking;
    }

    public String getBookingReference() {
        return bookingReference;
    }

    public void setBookingReference(String bookingReference) {
        this.bookingReference = bookingReference;
    }

    public Long getBookingId() {
        return bookingId;
    }

    public void setBookingId(Long bookingId) {
        this.bookingId = bookingId;
    }

    public String getBoardingPassState() {
        return boardingPassState;
    }

    public void setBoardingPassState(String boardingPassState) {
        this.boardingPassState = boardingPassState;
    }

    public boolean isEligibleForBoarding() {
        return eligibleForBoarding;
    }

    public void setEligibleForBoarding(boolean eligibleForBoarding) {
        this.eligibleForBoarding = eligibleForBoarding;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getBoardingPassId() {
        return boardingPassId;
    }

    public void setBoardingPassId(String boardingPassId) {
        this.boardingPassId = boardingPassId;
    }

    public String getVerificationToken() {
        return verificationToken;
    }

    public void setVerificationToken(String verificationToken) {
        this.verificationToken = verificationToken;
    }

    public LocalDateTime getIssuedAt() {
        return issuedAt;
    }

    public void setIssuedAt(LocalDateTime issuedAt) {
        this.issuedAt = issuedAt;
    }

    public BookingResponse getBooking() {
        return booking;
    }

    public void setBooking(BookingResponse booking) {
        this.booking = booking;
    }
}
