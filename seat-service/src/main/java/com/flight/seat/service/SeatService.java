package com.flight.seat.service;

import com.flight.seat.dto.*;

import java.util.List;

public interface SeatService {
    SeatResponse createSeat(SeatRequest request);
    List<SeatResponse> createBatchSeats(BatchSeatRequest request);
    List<SeatResponse> configureCabinSeats(CabinConfigurationRequest request);
    List<SeatResponse> getAllSeats();
    SeatResponse getSeatById(Long id);
    List<SeatResponse> getSeatsByFlightId(Long flightId);
    List<SeatResponse> getAvailableSeatsByFlightId(Long flightId);
    SeatResponse updateSeat(Long id, SeatRequest request);
    void deleteSeat(Long id);
    SeatResponse holdSeat(Long seatId, SeatHoldRequest request);
    SeatResponse bookSeat(Long seatId, SeatBookRequest request);
    SeatResponse releaseSeat(Long seatId);
    void releaseSeatByBookingId(Long bookingId);
    void markSeatCheckedIn(Long flightId, String seatNumber);

    /**
     * Seats currently reserved by a hold belonging to the given passenger, with the
     * server generated expiry timestamp and the remaining seconds. Used by the seat
     * selection page to restore an in-flight hold after a refresh instead of
     * restarting the timer.
     */
    List<SeatResponse> getActiveHolds(Long userId);

    /**
     * Hold state of a single seat, evaluated against server time.
     */
    SeatResponse getHoldStatus(Long seatId);

    /**
     * Releases every hold whose expiry timestamp has passed and returns how many
     * were released. Called by the scheduled cleanup task; every other seat
     * operation also expires stale holds lazily so availability is always correct.
     */
    int releaseExpiredHolds();
}
