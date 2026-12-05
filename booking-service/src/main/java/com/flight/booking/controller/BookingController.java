package com.flight.booking.controller;

import com.flight.booking.dto.*;
import com.flight.booking.service.BookingService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private static final Logger logger = LoggerFactory.getLogger(BookingController.class);

    @Autowired
    private BookingService bookingService;

    @PostMapping
    public ResponseEntity<BookingResponse> createBooking(@Valid @RequestBody BookingRequest request) {
        logger.info("REST request to create booking for user id: {}", request.getUserId());
        BookingResponse response = bookingService.createBooking(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<BookingResponse>> getAllBookings() {
        logger.info("REST request to get all bookings");
        List<BookingResponse> bookings = bookingService.getAllBookings();
        return ResponseEntity.ok(bookings);
    }

    @GetMapping("/{id}")
    public ResponseEntity<BookingResponse> getBookingById(@PathVariable("id") Long id) {
        logger.info("REST request to get booking id: {}", id);
        BookingResponse booking = bookingService.getBookingById(id);
        return ResponseEntity.ok(booking);
    }

    @GetMapping("/reference/{reference}")
    public ResponseEntity<BookingResponse> getBookingByReference(@PathVariable("reference") String reference) {
        logger.info("REST request to get booking by reference: {}", reference);
        BookingResponse booking = bookingService.getBookingByReference(reference);
        return ResponseEntity.ok(booking);
    }

    @GetMapping({"/user/{userId}", "/customer/{userId}"})
    public ResponseEntity<List<BookingResponse>> getBookingsByUserId(@PathVariable("userId") Long userId) {
        logger.info("REST request to get bookings for user id: {}", userId);
        List<BookingResponse> bookings = bookingService.getBookingsByUserId(userId);
        return ResponseEntity.ok(bookings);
    }

    @GetMapping("/flight/{flightId}")
    public ResponseEntity<List<BookingResponse>> getBookingsByFlightId(@PathVariable("flightId") Long flightId) {
        logger.info("REST request to get bookings for flight id: {}", flightId);
        List<BookingResponse> bookings = bookingService.getBookingsByFlightId(flightId);
        return ResponseEntity.ok(bookings);
    }

    @GetMapping("/flight/{flightId}/active")
    public ResponseEntity<List<BookingResponse>> getActiveBookingsByFlightId(@PathVariable("flightId") Long flightId) {
        logger.info("REST request to get active bookings for flight id: {}", flightId);
        List<BookingResponse> bookings = bookingService.getActiveBookingsByFlightId(flightId);
        return ResponseEntity.ok(bookings);
    }

    @PutMapping("/{id}")
    public ResponseEntity<BookingResponse> updateBooking(@PathVariable("id") Long id, @Valid @RequestBody BookingUpdateRequest request) {
        logger.info("REST request to update booking id: {}", id);
        BookingResponse response = bookingService.updateBooking(id, request);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBooking(@PathVariable("id") Long id) {
        logger.info("REST request to delete booking id: {}", id);
        bookingService.deleteBooking(id);
        return ResponseEntity.noContent().build();
    }

    // =========================================================================
    // EXACT REFUND POLICY & MULTI-STEP CANCELLATION WORKFLOW
    // =========================================================================

    @GetMapping("/{idOrRef}/cancellation-preview")
    public ResponseEntity<CancellationPreviewResponse> getCancellationPreview(@PathVariable("idOrRef") String idOrRef) {
        logger.info("REST request for cancellation preview: {}", idOrRef);
        CancellationPreviewResponse response = bookingService.getCancellationPreview(idOrRef);
        return ResponseEntity.ok(response);
    }

    @PostMapping({
            "/{idOrRef}/request-cancellation",
            "/{idOrRef}/cancel-request",
            "/reference/{idOrRef}/request-cancellation"
    })
    public ResponseEntity<BookingResponse> requestCancellation(
            @PathVariable("idOrRef") String idOrRef,
            @RequestBody(required = false) CancellationRequestDto request,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String userRole) {
        logger.info("REST request by user {} ({}) to request cancellation for booking: {}", userId, userRole, idOrRef);
        BookingResponse response = bookingService.requestCancellation(idOrRef, request, userId, userRole);
        return ResponseEntity.ok(response);
    }

    @GetMapping({"/cancellations/pending-support", "/support/pending-cancellations"})
    public ResponseEntity<List<BookingResponse>> getPendingSupportCancellations() {
        logger.info("REST request to get pending Support cancellations");
        List<BookingResponse> list = bookingService.getPendingSupportCancellations();
        return ResponseEntity.ok(list);
    }

    @PostMapping({
            "/{idOrRef}/support-review",
            "/support/{idOrRef}/review"
    })
    public ResponseEntity<BookingResponse> reviewCancellationBySupport(
            @PathVariable("idOrRef") String idOrRef,
            @Valid @RequestBody CancellationReviewRequest request,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail,
            @RequestHeader(value = "X-User-Role", required = false) String userRole) {
        String supportUser = userEmail != null ? userEmail : "Support Specialist (" + userRole + ")";
        logger.info("Support review for booking {}: decision={}, remarks={}", idOrRef, request.getDecision(), request.getRemarks());
        BookingResponse response = bookingService.reviewCancellationBySupport(idOrRef, request, supportUser);
        return ResponseEntity.ok(response);
    }

    @GetMapping({"/refunds/pending-admin", "/admin/pending-refunds"})
    public ResponseEntity<List<BookingResponse>> getPendingAdminRefunds() {
        logger.info("REST request to get pending Admin refunds");
        List<BookingResponse> list = bookingService.getPendingAdminRefunds();
        return ResponseEntity.ok(list);
    }

    @PostMapping({
            "/{idOrRef}/admin-review",
            "/admin/{idOrRef}/review"
    })
    public ResponseEntity<BookingResponse> reviewRefundByAdmin(
            @PathVariable("idOrRef") String idOrRef,
            @Valid @RequestBody CancellationReviewRequest request,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail,
            @RequestHeader(value = "X-User-Role", required = false) String userRole) {
        String adminUser = userEmail != null ? userEmail : "Administrator (" + userRole + ")";
        logger.info("Admin refund review for booking {}: decision={}, remarks={}", idOrRef, request.getDecision(), request.getRemarks());
        BookingResponse response = bookingService.reviewRefundByAdmin(idOrRef, request, adminUser);
        return ResponseEntity.ok(response);
    }

    @RequestMapping(value = {"/{idOrRef}/cancel", "/cancel/{idOrRef}", "/reference/{reference}/cancel"}, method = {RequestMethod.POST, RequestMethod.PUT, RequestMethod.PATCH})
    public ResponseEntity<BookingCancellationResponse> cancelBooking(
            @PathVariable(value = "idOrRef", required = false) String idOrRef,
            @PathVariable(value = "reference", required = false) String reference,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String userRole) {
        String target = (idOrRef != null && !idOrRef.trim().isEmpty()) ? idOrRef : reference;
        logger.info("REST request for direct cancellation: {} by user: {}, role: {}", target, userId, userRole);
        BookingCancellationResponse response = bookingService.cancelBookingWithRefund(target, userId, userRole);
        return ResponseEntity.ok(response);
    }

    @RequestMapping(value = {"/{idOrRef}/confirm", "/confirm/{idOrRef}"}, method = {RequestMethod.POST, RequestMethod.PUT, RequestMethod.PATCH})
    public ResponseEntity<BookingResponse> confirmBooking(
            @PathVariable("idOrRef") String idOrRef,
            @RequestParam(value = "paymentId", required = false, defaultValue = "1") Long paymentId) {
        logger.info("REST request to confirm booking: {} with paymentId: {}", idOrRef, paymentId);
        BookingResponse response = bookingService.confirmBookingByIdOrReference(idOrRef, paymentId);
        return ResponseEntity.ok(response);
    }

    @PostMapping({"/{idOrRef}/reschedule", "/reschedule/{idOrRef}"})
    public ResponseEntity<BookingResponse> rescheduleBooking(
            @PathVariable("idOrRef") String idOrRef,
            @RequestBody RescheduleBookingRequest request,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String userRole) {
        logger.info("REST request to reschedule booking: {} by user {}", idOrRef, userId);
        BookingResponse response = bookingService.rescheduleBooking(idOrRef, request, userId, userRole);
        return ResponseEntity.ok(response);
    }

    // =========================================================================
    // BOARDING PASS (authoritative state derived from the booking record)
    // =========================================================================

    @GetMapping("/{idOrRef}/boarding-pass")
    public ResponseEntity<BoardingPassResponse> getBoardingPass(
            @PathVariable("idOrRef") String idOrRef,
            @RequestParam(value = "passId", required = false) String passId,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String userRole) {
        logger.info("REST request for boarding pass of booking {} (passId={}) by user {}", idOrRef, passId, userId);
        BoardingPassResponse response = bookingService.getBoardingPass(idOrRef, passId, userId, userRole);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/boarding-pass/verify")
    public ResponseEntity<BoardingPassResponse> verifyBoardingPass(
            @RequestParam("token") String token,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String userRole) {
        logger.info("REST request to verify a boarding pass token");
        BoardingPassResponse response = bookingService.verifyBoardingPass(token, userId, userRole);
        return ResponseEntity.ok(response);
    }
}
