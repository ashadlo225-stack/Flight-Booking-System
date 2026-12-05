package com.flight.booking.service;

import com.flight.booking.dto.*;

import java.util.List;

public interface BookingService {

    BookingResponse createBooking(BookingRequest request);

    List<BookingResponse> getAllBookings();

    BookingResponse getBookingById(Long id);

    BookingResponse getBookingByReference(String reference);

    List<BookingResponse> getBookingsByUserId(Long userId);

    List<BookingResponse> getBookingsByFlightId(Long flightId);

    List<BookingResponse> getActiveBookingsByFlightId(Long flightId);

    BookingResponse updateBooking(Long id, BookingUpdateRequest request);

    void deleteBooking(Long id);

    BookingResponse cancelBooking(Long id);

    // Direct / legacy immediate cancellation
    BookingCancellationResponse cancelBookingWithRefund(String idOrRef, Long requestingUserId, String requestingRole);

    // Multi-tier Cancellation & Exact Refund Workflow
    CancellationPreviewResponse getCancellationPreview(String idOrRef);

    BookingResponse requestCancellation(String idOrRef, CancellationRequestDto request, Long requestingUserId, String requestingRole);

    List<BookingResponse> getPendingSupportCancellations();

    BookingResponse reviewCancellationBySupport(String idOrRef, CancellationReviewRequest request, String supportUser);

    List<BookingResponse> getPendingAdminRefunds();

    BookingResponse reviewRefundByAdmin(String idOrRef, CancellationReviewRequest request, String adminUser);

    BookingResponse confirmBooking(Long id, Long paymentId);

    BookingResponse confirmBookingByIdOrReference(String idOrRef, Long paymentId);

    void handlePaymentSuccess(Long bookingId, Long paymentId);

    void handlePaymentFailure(Long bookingId, String reason);

    void handleCheckInCompleted(Long bookingId);

    BookingResponse rescheduleBooking(String idOrRef, RescheduleBookingRequest request,
                                      Long requestingUserId, String requestingRole);

    /**
     * Returns the authoritative boarding pass for a booking.
     *
     * @param passId the pass the caller is holding, or {@code null} to request the current pass.
     *               A pass issued before a reschedule no longer matches and is rejected as superseded.
     */
    BoardingPassResponse getBoardingPass(String idOrRef, String passId, Long requestingUserId, String requestingRole);

    /** Re-validates a presented pass token against the current booking state. */
    BoardingPassResponse verifyBoardingPass(String token, Long requestingUserId, String requestingRole);
}