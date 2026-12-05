package com.flight.booking.entity;

import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "bookings")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "booking_reference", nullable = false, unique = true, length = 50)
    private String bookingReference;

    // Legacy PNR column kept by existing databases: NOT NULL, no default, VARCHAR(10).
    // It is not part of the public API but must be populated on insert, otherwise the
    // database rejects every booking with "Field 'pnr' doesn't have a default value".
    @Column(name = "pnr", nullable = false, length = 10)
    private String pnr;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "flight_id", nullable = false)
    private Long flightId;

    // Primary passenger representation for backward compatibility & queries
    @Column(name = "passenger_name", nullable = false, length = 150)
    private String passengerName;

    @Column(name = "passenger_email", nullable = false, length = 150)
    private String passengerEmail;

    @Column(name = "passenger_phone", nullable = false, length = 30)
    private String passengerPhone;

    @Column(name = "passenger_date_of_birth")
    private LocalDate passengerDateOfBirth;

    @Column(name = "passenger_gender", length = 20)
    private String passengerGender;

    @Column(name = "seat_number", nullable = false, length = 20)
    private String seatNumber;

    @Column(name = "fare_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal fareAmount;

    @Column(name = "booking_status", nullable = false, length = 50)
    private String bookingStatus = "PENDING"; // PENDING, CONFIRMED, CANCELLATION_REQUESTED, CANCELLED, FAILED

    @Column(name = "payment_status", nullable = false, length = 50)
    private String paymentStatus = "PENDING"; // PENDING, SUCCESS, FAILED, REFUND_PENDING_ADMIN_APPROVAL, REFUND_APPROVED, REFUNDED

    @Column(name = "check_in_status", nullable = false, length = 50)
    private String checkInStatus = "NOT_CHECKED_IN"; // NOT_CHECKED_IN, CHECKED_IN

    // Multi-passenger support (1 to 5 passengers)
    @OneToMany(mappedBy = "booking", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JsonManagedReference
    private List<BookingPassenger> passengers = new ArrayList<>();

    // Multi-tier Cancellation & Locked Refund Audit Fields
    @Column(name = "cancellation_status", length = 60)
    private String cancellationStatus = "NONE"; // NONE, CANCELLATION_REQUESTED, SUPPORT_APPROVED, SUPPORT_REJECTED, REFUND_PENDING_ADMIN_APPROVAL, REFUND_APPROVED, REFUND_REJECTED, CANCELLED

    @Column(name = "cancellation_requested_at")
    private LocalDateTime cancellationRequestedAt;

    @Column(name = "hours_before_departure_at_request")
    private Double hoursBeforeDepartureAtRequest;

    @Column(name = "applied_refund_policy", length = 100)
    private String appliedRefundPolicy;

    @Column(name = "refund_percentage")
    private Integer refundPercentage;

    @Column(name = "eligible_refund_amount", precision = 10, scale = 2)
    private BigDecimal eligibleRefundAmount;

    @Column(name = "calculated_refund_amount", precision = 10, scale = 2)
    private BigDecimal calculatedRefundAmount;

    @Column(name = "support_reviewed_by", length = 100)
    private String supportReviewedBy;

    @Column(name = "support_reviewed_at")
    private LocalDateTime supportReviewedAt;

    @Column(name = "support_remarks", length = 500)
    private String supportRemarks;

    @Column(name = "admin_reviewed_by", length = 100)
    private String adminReviewedBy;

    @Column(name = "admin_reviewed_at")
    private LocalDateTime adminReviewedAt;

    @Column(name = "admin_remarks", length = 500)
    private String adminRemarks;

    @Column(name = "refund_transaction_ref", length = 100)
    private String refundTransactionRef;

    @Column(name = "refund_completed_at")
    private LocalDateTime refundCompletedAt;

    @Column(name = "is_rescheduled")
    private Boolean isRescheduled = false;

    @Column(name = "rescheduled_at")
    private LocalDateTime rescheduledAt;

    @Column(name = "original_flight_id")
    private Long originalFlightId;

    @Column(name = "trip_type", length = 30)
    private String tripType = "ONE_WAY"; // ONE_WAY, ROUND_TRIP, MULTI_CITY

    @Column(name = "parent_booking_reference", length = 60)
    private String parentBookingReference;

    @Column(name = "segment_index")
    private Integer segmentIndex = 0;

    @Column(name = "meal_total_amount", precision = 10, scale = 2)
    private BigDecimal mealTotalAmount = BigDecimal.ZERO;

    @Column(name = "total_amount", precision = 10, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public Booking() {
    }

    public Booking(Long id, String bookingReference, Long userId, Long flightId, String passengerName,
                   String passengerEmail, String passengerPhone, LocalDate passengerDateOfBirth,
                   String passengerGender, String seatNumber, BigDecimal fareAmount, String bookingStatus,
                   String paymentStatus, String checkInStatus) {
        this.id = id;
        this.bookingReference = bookingReference;
        this.userId = userId;
        this.flightId = flightId;
        this.passengerName = passengerName;
        this.passengerEmail = passengerEmail;
        this.passengerPhone = passengerPhone;
        this.passengerDateOfBirth = passengerDateOfBirth;
        this.passengerGender = passengerGender;
        this.seatNumber = seatNumber;
        this.fareAmount = fareAmount;
        this.bookingStatus = bookingStatus;
        this.paymentStatus = paymentStatus;
        this.checkInStatus = checkInStatus;
    }

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
        if (this.cancellationStatus == null) {
            this.cancellationStatus = "NONE";
        }
        initialiseLegacyPnr();
    }

    /**
     * Populates the legacy PNR column from the booking reference when it is still empty.
     * Called explicitly by the booking service and again from {@link #onCreate()} as a
     * safety net for any other insert path.
     */
    public void initialiseLegacyPnr() {
        if (this.pnr == null || this.pnr.trim().isEmpty()) {
            this.pnr = deriveLegacyPnr(this.bookingReference);
        }
    }

    /**
     * Derives the legacy PNR value from the booking reference so that the short
     * VARCHAR(10) column is always populated (e.g. "BK-4E4EAA35" -> "4E4EAA35").
     */
    private static String deriveLegacyPnr(String bookingReference) {
        if (bookingReference == null || bookingReference.trim().isEmpty()) {
            return null;
        }
        String candidate = bookingReference.trim();
        if (candidate.startsWith("BK-")) {
            candidate = candidate.substring(3);
        }
        if (candidate.isEmpty()) {
            return null;
        }
        return candidate.length() > 10 ? candidate.substring(0, 10) : candidate;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public void addPassenger(BookingPassenger passenger) {
        this.passengers.add(passenger);
        passenger.setBooking(this);
    }

    public void removePassenger(BookingPassenger passenger) {
        this.passengers.remove(passenger);
        passenger.setBooking(null);
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getBookingReference() {
        return bookingReference;
    }

    public void setBookingReference(String bookingReference) {
        this.bookingReference = bookingReference;
    }

    public String getPnr() {
        return pnr;
    }

    public void setPnr(String pnr) {
        this.pnr = pnr;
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

    public String getBookingStatus() {
        return bookingStatus;
    }

    public void setBookingStatus(String bookingStatus) {
        this.bookingStatus = bookingStatus;
    }

    public String getPaymentStatus() {
        return paymentStatus;
    }

    public void setPaymentStatus(String paymentStatus) {
        this.paymentStatus = paymentStatus;
    }

    public String getCheckInStatus() {
        return checkInStatus;
    }

    public void setCheckInStatus(String checkInStatus) {
        this.checkInStatus = checkInStatus;
    }

    public List<BookingPassenger> getPassengers() {
        return passengers;
    }

    public void setPassengers(List<BookingPassenger> passengers) {
        this.passengers = passengers;
    }

    public String getCancellationStatus() {
        return cancellationStatus;
    }

    public void setCancellationStatus(String cancellationStatus) {
        this.cancellationStatus = cancellationStatus;
    }

    public LocalDateTime getCancellationRequestedAt() {
        return cancellationRequestedAt;
    }

    public void setCancellationRequestedAt(LocalDateTime cancellationRequestedAt) {
        this.cancellationRequestedAt = cancellationRequestedAt;
    }

    public Double getHoursBeforeDepartureAtRequest() {
        return hoursBeforeDepartureAtRequest;
    }

    public void setHoursBeforeDepartureAtRequest(Double hoursBeforeDepartureAtRequest) {
        this.hoursBeforeDepartureAtRequest = hoursBeforeDepartureAtRequest;
    }

    public String getAppliedRefundPolicy() {
        return appliedRefundPolicy;
    }

    public void setAppliedRefundPolicy(String appliedRefundPolicy) {
        this.appliedRefundPolicy = appliedRefundPolicy;
    }

    public Integer getRefundPercentage() {
        return refundPercentage;
    }

    public void setRefundPercentage(Integer refundPercentage) {
        this.refundPercentage = refundPercentage;
    }

    public BigDecimal getEligibleRefundAmount() {
        return eligibleRefundAmount;
    }

    public void setEligibleRefundAmount(BigDecimal eligibleRefundAmount) {
        this.eligibleRefundAmount = eligibleRefundAmount;
    }

    public BigDecimal getCalculatedRefundAmount() {
        return calculatedRefundAmount;
    }

    public void setCalculatedRefundAmount(BigDecimal calculatedRefundAmount) {
        this.calculatedRefundAmount = calculatedRefundAmount;
    }

    public String getSupportReviewedBy() {
        return supportReviewedBy;
    }

    public void setSupportReviewedBy(String supportReviewedBy) {
        this.supportReviewedBy = supportReviewedBy;
    }

    public LocalDateTime getSupportReviewedAt() {
        return supportReviewedAt;
    }

    public void setSupportReviewedAt(LocalDateTime supportReviewedAt) {
        this.supportReviewedAt = supportReviewedAt;
    }

    public String getSupportRemarks() {
        return supportRemarks;
    }

    public void setSupportRemarks(String supportRemarks) {
        this.supportRemarks = supportRemarks;
    }

    public String getAdminReviewedBy() {
        return adminReviewedBy;
    }

    public void setAdminReviewedBy(String adminReviewedBy) {
        this.adminReviewedBy = adminReviewedBy;
    }

    public LocalDateTime getAdminReviewedAt() {
        return adminReviewedAt;
    }

    public void setAdminReviewedAt(LocalDateTime adminReviewedAt) {
        this.adminReviewedAt = adminReviewedAt;
    }

    public String getAdminRemarks() {
        return adminRemarks;
    }

    public void setAdminRemarks(String adminRemarks) {
        this.adminRemarks = adminRemarks;
    }

    public String getRefundTransactionRef() {
        return refundTransactionRef;
    }

    public void setRefundTransactionRef(String refundTransactionRef) {
        this.refundTransactionRef = refundTransactionRef;
    }

    public LocalDateTime getRefundCompletedAt() {
        return refundCompletedAt;
    }

    public void setRefundCompletedAt(LocalDateTime refundCompletedAt) {
        this.refundCompletedAt = refundCompletedAt;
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

    public Boolean getIsRescheduled() {
        return isRescheduled;
    }

    public void setIsRescheduled(Boolean isRescheduled) {
        this.isRescheduled = isRescheduled;
    }

    public LocalDateTime getRescheduledAt() {
        return rescheduledAt;
    }

    public void setRescheduledAt(LocalDateTime rescheduledAt) {
        this.rescheduledAt = rescheduledAt;
    }

    public Long getOriginalFlightId() {
        return originalFlightId;
    }

    public void setOriginalFlightId(Long originalFlightId) {
        this.originalFlightId = originalFlightId;
    }

    public String getTripType() {
        return tripType != null ? tripType : "ONE_WAY";
    }

    public void setTripType(String tripType) {
        this.tripType = tripType;
    }

    public String getParentBookingReference() {
        return parentBookingReference != null ? parentBookingReference : bookingReference;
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

    public BigDecimal getTotalAmount() {
        if (totalAmount != null) return totalAmount;
        BigDecimal base = fareAmount != null ? fareAmount : BigDecimal.ZERO;
        BigDecimal meals = mealTotalAmount != null ? mealTotalAmount : BigDecimal.ZERO;
        return base.add(meals);
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = totalAmount;
    }
}
