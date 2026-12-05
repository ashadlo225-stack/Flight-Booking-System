package com.flight.seat.controller;

import com.flight.seat.dto.*;
import com.flight.seat.service.SeatInventoryService;
import com.flight.seat.service.SeatService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/seats")
public class SeatController {

    private static final Logger logger = LoggerFactory.getLogger(SeatController.class);

    @Autowired
    private SeatService seatService;

    @Autowired
    private SeatInventoryService seatInventoryService;

    @PostMapping
    public ResponseEntity<SeatResponse> createSeat(@Valid @RequestBody SeatRequest request) {
        logger.info("REST request to create seat: {} for flight id: {}", request.getSeatNumber(), request.getFlightId());
        SeatResponse response = seatService.createSeat(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @PostMapping({"/batch", "/bulk"})
    public ResponseEntity<List<SeatResponse>> createBatchSeats(@Valid @RequestBody BatchSeatRequest request) {
        logger.info("REST request to batch create seats for flight id: {}", request.getFlightId());
        List<SeatResponse> response = seatService.createBatchSeats(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @PostMapping({"/configure-cabin", "/cabin-config"})
    public ResponseEntity<List<SeatResponse>> configureCabinSeats(@Valid @RequestBody CabinConfigurationRequest request) {
        logger.info("REST request to configure cabin seats for flight id: {}", request.getFlightId());
        List<SeatResponse> response = seatService.configureCabinSeats(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    /**
     * Seats this passenger is currently holding, including the server generated
     * expiry timestamp and remaining seconds. The seat selection page uses this to
     * restore a live hold after a refresh instead of starting a new countdown.
     */
    @GetMapping("/holds")
    public ResponseEntity<List<SeatResponse>> getActiveHolds(
            @RequestParam(value = "userId", required = false) Long userId,
            @RequestHeader(value = "X-User-Id", required = false) Long headerUserId) {
        Long effectiveUserId = userId != null ? userId : headerUserId;
        logger.info("REST request to get active seat holds for user id: {}", effectiveUserId);
        return ResponseEntity.ok(seatService.getActiveHolds(effectiveUserId));
    }

    /**
     * Server evaluated hold state of one seat. Returns {@code holdActive=false} and
     * no remaining seconds once the two minute hold has expired.
     */
    @GetMapping("/{seatId}/hold-status")
    public ResponseEntity<SeatResponse> getHoldStatus(@PathVariable("seatId") Long seatId) {
        logger.info("REST request to get hold status for seat id: {}", seatId);
        return ResponseEntity.ok(seatService.getHoldStatus(seatId));
    }

    @GetMapping
    public ResponseEntity<List<SeatResponse>> getAllSeats() {
        logger.info("REST request to get all seats");
        List<SeatResponse> seats = seatService.getAllSeats();
        return ResponseEntity.ok(seats);
    }

    @GetMapping("/{id}")
    public ResponseEntity<SeatResponse> getSeatById(@PathVariable("id") Long id) {
        logger.info("REST request to get seat id: {}", id);
        SeatResponse seat = seatService.getSeatById(id);
        return ResponseEntity.ok(seat);
    }

    @GetMapping("/flight/{flightId}")
    public ResponseEntity<List<SeatResponse>> getSeatsByFlightId(@PathVariable("flightId") Long flightId) {
        logger.info("REST request to get seats for flight id: {}", flightId);
        List<SeatResponse> seats = seatService.getSeatsByFlightId(flightId);
        return ResponseEntity.ok(seats);
    }

    @GetMapping({"/flight/{flightId}/available", "/available/flight/{flightId}", "/available/{flightId}"})
    public ResponseEntity<List<SeatResponse>> getAvailableSeatsByFlightId(@PathVariable("flightId") Long flightId) {
        logger.info("REST request to get available seats for flight id: {}", flightId);
        List<SeatResponse> seats = seatService.getAvailableSeatsByFlightId(flightId);
        return ResponseEntity.ok(seats);
    }

    @PutMapping("/{id}")
    public ResponseEntity<SeatResponse> updateSeat(@PathVariable("id") Long id, @Valid @RequestBody SeatRequest request) {
        logger.info("REST request to update seat id: {}", id);
        SeatResponse response = seatService.updateSeat(id, request);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteSeat(@PathVariable("id") Long id) {
        logger.info("REST request to delete seat id: {}", id);
        seatService.deleteSeat(id);
        return ResponseEntity.noContent().build();
    }

    @RequestMapping(value = {"/{seatId}/hold", "/hold/{seatId}"}, method = {RequestMethod.POST, RequestMethod.PUT})
    public ResponseEntity<SeatResponse> holdSeat(@PathVariable("seatId") Long seatId, @RequestBody(required = false) SeatHoldRequest request) {
        logger.info("REST request to hold seat id: {}", seatId);
        SeatResponse response = seatService.holdSeat(seatId, request);
        return ResponseEntity.ok(response);
    }

    @RequestMapping(value = {"/{seatId}/book", "/book/{seatId}"}, method = {RequestMethod.POST, RequestMethod.PUT})
    public ResponseEntity<SeatResponse> bookSeat(@PathVariable("seatId") Long seatId, @Valid @RequestBody SeatBookRequest request) {
        logger.info("REST request to book seat id: {} for booking id: {}", seatId, request.getBookingId());
        SeatResponse response = seatService.bookSeat(seatId, request);
        return ResponseEntity.ok(response);
    }

    @RequestMapping(value = {"/{seatId}/release", "/release/{seatId}"}, method = {RequestMethod.POST, RequestMethod.PUT, RequestMethod.DELETE})
    public ResponseEntity<SeatResponse> releaseSeat(@PathVariable("seatId") Long seatId) {
        logger.info("REST request to release seat id: {}", seatId);
        SeatResponse response = seatService.releaseSeat(seatId);
        return ResponseEntity.ok(response);
    }

    /**
     * Releases every hold whose two minute lifetime has passed. Exposed for
     * operators and for verifying cleanup without waiting for the scheduled task.
     */
    @PostMapping("/holds/release-expired")
    public ResponseEntity<java.util.Map<String, Object>> releaseExpiredHolds() {
        int released = seatService.releaseExpiredHolds();
        logger.info("REST request to release expired holds released {} seat(s)", released);
        return ResponseEntity.ok(java.util.Map.of("releasedHolds", released));
    }

    /**
     * Repairs missing seat inventory for every eligible existing flight. Safe to
     * call repeatedly: flights that already have rows are skipped.
     */
    @PostMapping("/backfill")
    public ResponseEntity<SeatInventoryService.BackfillResult> backfillInventory() {
        logger.info("REST request to backfill missing seat inventory");
        return ResponseEntity.ok(seatInventoryService.backfill());
    }

    @PatchMapping("/flight/{flightId}/seat/{seatNumber}/checkin")
    public ResponseEntity<Void> markSeatCheckedIn(@PathVariable("flightId") Long flightId, @PathVariable("seatNumber") String seatNumber) {
        logger.info("REST request to mark seat {} as checked in for flight id: {}", seatNumber, flightId);
        seatService.markSeatCheckedIn(flightId, seatNumber);
        return ResponseEntity.ok().build();
    }
}
