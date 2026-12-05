package com.flight.checkin.controller;

import com.flight.checkin.dto.*;
import com.flight.checkin.security.UserPrincipal;
import com.flight.checkin.service.CheckInService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping({"/api/checkins", "/checkins"})
public class CheckInController {

    private static final Logger logger = LoggerFactory.getLogger(CheckInController.class);

    @Autowired
    private CheckInService checkInService;

    @GetMapping("/eligibility")
    public ResponseEntity<EligibilityResponse> checkEligibility(
            @RequestParam("bookingId") String bookingId,
            @RequestParam("passengerId") String passengerId,
            @RequestParam("flightId") String flightId,
            @AuthenticationPrincipal UserPrincipal principal) {
        logger.info("REST request to check check-in eligibility for booking: {}, passenger: {}, flight: {}",
                bookingId, passengerId, flightId);
        EligibilityResponse response = checkInService.checkEligibility(bookingId, passengerId, flightId, principal);
        return ResponseEntity.ok(response);
    }

    @PostMapping
    public ResponseEntity<CheckInResponse> createCheckIn(
            @Valid @RequestBody CheckInRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        logger.info("REST request to create check-in for booking id: {}", request.getBookingId());
        CheckInResponse response = checkInService.createCheckIn(request, principal);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping("/{id}")
    public ResponseEntity<CheckInResponse> getCheckInById(
            @PathVariable("id") Long id,
            @AuthenticationPrincipal UserPrincipal principal) {
        logger.info("REST request to get check-in id: {}", id);
        CheckInResponse checkIn = checkInService.getCheckInById(id, principal);
        return ResponseEntity.ok(checkIn);
    }

    @GetMapping("/booking/{bookingId}")
    public ResponseEntity<CheckInResponse> getCheckInByBookingId(
            @PathVariable("bookingId") String bookingId,
            @AuthenticationPrincipal UserPrincipal principal) {
        logger.info("REST request to get check-in by booking id: {}", bookingId);
        CheckInResponse checkIn = checkInService.getCheckInByBookingId(bookingId, principal);
        return ResponseEntity.ok(checkIn);
    }

    @GetMapping("/reference/{reference}")
    public ResponseEntity<CheckInResponse> getCheckInByReference(
            @PathVariable("reference") String reference,
            @AuthenticationPrincipal UserPrincipal principal) {
        logger.info("REST request to get check-in by reference: {}", reference);
        CheckInResponse checkIn = checkInService.getCheckInByReference(reference, principal);
        return ResponseEntity.ok(checkIn);
    }

    @PutMapping("/{id}")
    public ResponseEntity<CheckInResponse> updateCheckIn(
            @PathVariable("id") Long id,
            @RequestBody CheckInRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        logger.info("REST request to update check-in id: {}", id);
        CheckInResponse response = checkInService.updateCheckIn(id, request, principal);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/complete")
    public ResponseEntity<CheckInResponse> completeCheckIn(
            @PathVariable("id") Long id,
            @AuthenticationPrincipal UserPrincipal principal) {
        logger.info("REST request to complete check-in id: {}", id);
        CheckInResponse response = checkInService.completeCheckIn(id, principal);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{id}/seat")
    public ResponseEntity<CheckInResponse> updateSeat(
            @PathVariable("id") Long id,
            @Valid @RequestBody SeatChangeRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        logger.info("REST request to change seat for check-in id: {} to {}", id, request.getSeatNumber());
        CheckInResponse response = checkInService.updateSeat(id, request, principal);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{id}/baggage")
    public ResponseEntity<CheckInResponse> updateBaggage(
            @PathVariable("id") Long id,
            @Valid @RequestBody BaggageUpdateRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        logger.info("REST request to update baggage for check-in id: {}", id);
        CheckInResponse response = checkInService.updateBaggage(id, request, principal);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}/boarding-pass")
    public ResponseEntity<BoardingPassResponse> getBoardingPass(
            @PathVariable("id") Long id,
            @AuthenticationPrincipal UserPrincipal principal) {
        logger.info("REST request to get boarding pass for check-in id: {}", id);
        BoardingPassResponse response = checkInService.getBoardingPass(id, principal);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<CheckInResponse> deleteCheckIn(
            @PathVariable("id") Long id,
            @AuthenticationPrincipal UserPrincipal principal) {
        logger.info("REST request to cancel check-in id: {}", id);
        CheckInResponse response = checkInService.cancelCheckIn(id, principal);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<CheckInResponse> cancelCheckIn(
            @PathVariable("id") Long id,
            @AuthenticationPrincipal UserPrincipal principal) {
        logger.info("REST request to cancel check-in id: {}", id);
        CheckInResponse response = checkInService.cancelCheckIn(id, principal);
        return ResponseEntity.ok(response);
    }

    // Staff access endpoints
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','SUPPORT','AIRPORT_ADMIN','AIRCRAFT_COMPANY_ADMIN')")
    public ResponseEntity<List<CheckInResponse>> getAllCheckIns(
            @AuthenticationPrincipal UserPrincipal principal) {
        logger.info("REST request to list all check-in records by staff role");
        List<CheckInResponse> list = checkInService.getAllCheckIns(principal);
        return ResponseEntity.ok(list);
    }

    @GetMapping("/flight/{flightId}")
    @PreAuthorize("hasAnyRole('ADMIN','AIRPORT_ADMIN','AIRCRAFT_COMPANY_ADMIN')")
    public ResponseEntity<List<CheckInResponse>> getCheckInsByFlight(
            @PathVariable("flightId") String flightId,
            @AuthenticationPrincipal UserPrincipal principal) {
        logger.info("REST request to get check-ins for flight: {}", flightId);
        List<CheckInResponse> list = checkInService.getCheckInsByFlightId(flightId, principal);
        return ResponseEntity.ok(list);
    }
}
