package com.flight.seat.service;

import com.flight.seat.dto.*;
import com.flight.seat.entity.Seat;
import com.flight.seat.exception.InvalidSeatException;
import com.flight.seat.exception.ResourceNotFoundException;
import com.flight.seat.exception.SeatAlreadyBookedException;
import com.flight.seat.messaging.SeatBookedEvent;
import com.flight.seat.messaging.SeatEventPublisher;
import com.flight.seat.messaging.SeatHeldEvent;
import com.flight.seat.messaging.SeatReleasedEvent;
import com.flight.seat.repository.SeatRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional
public class SeatServiceImpl implements SeatService {

    private static final Logger logger = LoggerFactory.getLogger(SeatServiceImpl.class);

    /**
     * Every seat hold lasts exactly two minutes. The duration is fixed server side
     * and is never taken from the client.
     */
    public static final long HOLD_DURATION_MINUTES = 2;

    @Autowired
    private SeatRepository seatRepository;

    @Autowired
    private SeatEventPublisher seatEventPublisher;

    @Autowired(required = false)
    private SeatInventoryService seatInventoryService;

    /**
     * Server clock used for all hold decisions. Optional so lightweight unit tests
     * that do not wire a clock still run against the system clock.
     */
    @Autowired(required = false)
    private Clock clock;

    @Value("${seat.hold.duration-minutes:2}")
    private long holdDurationMinutes = HOLD_DURATION_MINUTES;

    private LocalDateTime now() {
        return clock != null ? LocalDateTime.now(clock) : LocalDateTime.now();
    }

    @Override
    public SeatResponse createSeat(SeatRequest request) {
        logger.info("Creating seat {} for flight id {}", request.getSeatNumber(), request.getFlightId());

        if (seatRepository.existsByFlightIdAndSeatNumber(request.getFlightId(), request.getSeatNumber().toUpperCase())) {
            throw new SeatAlreadyBookedException("Seat " + request.getSeatNumber() + " already exists for flight " + request.getFlightId());
        }

        Seat seat = new Seat();
        seat.setFlightId(request.getFlightId());
        seat.setSeatNumber(request.getSeatNumber().toUpperCase());
        seat.setSeatClass(request.getSeatClass() != null ? request.getSeatClass().toUpperCase() : "ECONOMY");
        seat.setStatus(request.getStatus() != null ? request.getStatus().toUpperCase() : "AVAILABLE");
        seat.setBookingId(request.getBookingId());

        Seat saved = seatRepository.save(seat);
        return mapToSeatResponse(saved, now());
    }

    @Override
    public List<SeatResponse> createBatchSeats(BatchSeatRequest request) {
        logger.info("Creating batch seats for flight id {} across {} rows", request.getFlightId(), request.getRows());

        CabinConfigurationRequest config = new CabinConfigurationRequest();
        config.setFlightId(request.getFlightId());
        if (request.getRows() >= 20) {
            config.setBusinessSeats(20);
            config.setPremiumEconomySeats(30);
            config.setEconomySeats(100);
            config.setColumnsPerRow(6);
        } else {
            config.setBusinessSeats(4);
            config.setPremiumEconomySeats(0);
            config.setEconomySeats((request.getRows() - 1) * 4);
            config.setColumnsPerRow(4);
        }
        return configureCabinSeats(config);
    }

    @Override
    public List<SeatResponse> configureCabinSeats(CabinConfigurationRequest request) {
        logger.info("Configuring cabin seats for flight id {}: Business={}, PremiumEconomy={}, Economy={}, Columns={}",
                request.getFlightId(), request.getBusinessSeats(), request.getPremiumEconomySeats(),
                request.getEconomySeats(), request.getColumnsPerRow());

        if (Boolean.TRUE.equals(request.getClearExisting())) {
            List<Seat> existing = seatRepository.findByFlightId(request.getFlightId());
            boolean hasBookedSeats = existing.stream().anyMatch(s -> "BOOKED".equalsIgnoreCase(s.getStatus()) || "CHECKED_IN".equalsIgnoreCase(s.getStatus()));
            if (!hasBookedSeats) {
                seatRepository.deleteByFlightId(request.getFlightId());
                seatRepository.flush();
            }
        }

        List<Seat> createdSeats = new ArrayList<>();
        String[] columns = (request.getColumnsPerRow() == 4) ?
                new String[]{"A", "B", "C", "D"} :
                new String[]{"A", "B", "C", "D", "E", "F"};

        int currentRow = 1;

        // 1. Generate Business Seats
        int businessRemaining = request.getBusinessSeats();
        while (businessRemaining > 0) {
            for (String col : columns) {
                if (businessRemaining <= 0) break;
                String seatNumber = currentRow + col;
                if (!seatRepository.existsByFlightIdAndSeatNumber(request.getFlightId(), seatNumber)) {
                    createdSeats.add(new Seat(null, request.getFlightId(), seatNumber, "BUSINESS", "AVAILABLE", null));
                }
                businessRemaining--;
            }
            currentRow++;
        }

        // 2. Generate Premium Economy Seats
        int premiumRemaining = request.getPremiumEconomySeats();
        while (premiumRemaining > 0) {
            for (String col : columns) {
                if (premiumRemaining <= 0) break;
                String seatNumber = currentRow + col;
                if (!seatRepository.existsByFlightIdAndSeatNumber(request.getFlightId(), seatNumber)) {
                    createdSeats.add(new Seat(null, request.getFlightId(), seatNumber, "PREMIUM_ECONOMY", "AVAILABLE", null));
                }
                premiumRemaining--;
            }
            currentRow++;
        }

        // 3. Generate Economy Seats
        int economyRemaining = request.getEconomySeats();
        while (economyRemaining > 0) {
            for (String col : columns) {
                if (economyRemaining <= 0) break;
                String seatNumber = currentRow + col;
                if (!seatRepository.existsByFlightIdAndSeatNumber(request.getFlightId(), seatNumber)) {
                    createdSeats.add(new Seat(null, request.getFlightId(), seatNumber, "ECONOMY", "AVAILABLE", null));
                }
                economyRemaining--;
            }
            currentRow++;
        }

        List<Seat> saved = seatRepository.saveAll(createdSeats);
        logger.info("Successfully created/updated {} seats for flight id {}", saved.size(), request.getFlightId());

        LocalDateTime now = now();
        List<Seat> all = seatRepository.findByFlightId(request.getFlightId());
        releaseExpiredHoldsIn(all, now);
        return all.stream()
                .map(seat -> mapToSeatResponse(seat, now))
                .collect(Collectors.toList());
    }

    @Override
    public List<SeatResponse> getAllSeats() {
        LocalDateTime now = now();
        releaseExpiredHoldsIn(seatRepository.findExpiredHolds(now), now);
        return seatRepository.findAll().stream()
                .map(seat -> mapToSeatResponse(seat, now))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public SeatResponse getSeatById(Long id) {
        Seat seat = seatRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Seat not found with id: " + id));
        return mapToSeatResponse(seat, now());
    }

    @Override
    public List<SeatResponse> getSeatsByFlightId(Long flightId) {
        List<Seat> seats = seatRepository.findByFlightId(flightId);
        if (seats.isEmpty() && seatInventoryService != null) {
            logger.info("No seats found for flight id {}, provisioning from the configured layout...", flightId);
            seats = seatInventoryService.ensureSeats(flightId);
        }
        if (seats.isEmpty()) {
            return new ArrayList<>();
        }

        LocalDateTime now = now();
        // Expired holds are released before the map is built, so a hold can never
        // block another passenger even if the cleanup task has not run yet.
        releaseExpiredHoldsIn(seats, now);

        return seats.stream()
                .map(seat -> mapToSeatResponse(seat, now))
                .collect(Collectors.toList());
    }

    @Override
    public List<SeatResponse> getAvailableSeatsByFlightId(Long flightId) {
        List<Seat> seats = seatRepository.findByFlightId(flightId);
        if (seats.isEmpty() && seatInventoryService != null) {
            logger.info("No seats found for flight id {}, provisioning from the configured layout...", flightId);
            seats = seatInventoryService.ensureSeats(flightId);
        }

        LocalDateTime now = now();
        releaseExpiredHoldsIn(seats, now);

        return seats.stream()
                .filter(seat -> "AVAILABLE".equalsIgnoreCase(seat.getStatus()))
                .map(seat -> mapToSeatResponse(seat, now))
                .collect(Collectors.toList());
    }

    @Override
    public SeatResponse updateSeat(Long id, SeatRequest request) {
        Seat seat = seatRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Seat not found with id: " + id));

        seat.setFlightId(request.getFlightId());
        seat.setSeatNumber(request.getSeatNumber().toUpperCase());
        if (request.getSeatClass() != null) {
            seat.setSeatClass(request.getSeatClass().toUpperCase());
        }
        if (request.getStatus() != null) {
            seat.setStatus(request.getStatus().toUpperCase());
            if (!"HELD".equalsIgnoreCase(seat.getStatus())) {
                seat.clearHold();
            }
        }
        seat.setBookingId(request.getBookingId());

        Seat updated = seatRepository.save(seat);
        return mapToSeatResponse(updated, now());
    }

    @Override
    public void deleteSeat(Long id) {
        Seat seat = seatRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Seat not found with id: " + id));
        seatRepository.delete(seat);
    }

    /**
     * Reserves a seat for two minutes.
     *
     * <p>The row is locked for the duration of the transaction, so two passengers
     * racing for the same seat are serialized: the first one wins and the second
     * receives a 409. An expired hold is released first, which is what allows the
     * seat to be taken over by another passenger immediately.
     *
     * <p>Re-holding a seat that this same passenger still holds returns the existing
     * hold untouched. The timer is never restarted, so a page refresh cannot buy
     * another two minutes.
     */
    @Override
    public SeatResponse holdSeat(Long seatId, SeatHoldRequest request) {
        Long userId = request != null ? request.getUserId() : null;
        LocalDateTime now = now();

        Seat seat = seatRepository.findWithLockById(seatId)
                .orElseThrow(() -> new ResourceNotFoundException("Seat not found with id: " + seatId));

        if (seat.hasExpiredHold(now)) {
            releaseHoldOn(seat, now, "expired before a new hold was requested");
        }

        if ("HELD".equalsIgnoreCase(seat.getStatus())) {
            if (userId != null && userId.equals(seat.getHeldBy())) {
                logger.info("Seat {} is already held by user {} until {}; keeping the existing expiry",
                        seat.getSeatNumber(), userId, seat.getExpiresAt());
                return mapToSeatResponse(seat, now);
            }
            throw new SeatAlreadyBookedException("Seat " + seat.getSeatNumber() + " is currently held by another passenger");
        }

        if (!"AVAILABLE".equalsIgnoreCase(seat.getStatus())) {
            throw new SeatAlreadyBookedException("Seat " + seat.getSeatNumber() + " is currently " + seat.getStatus() + " and cannot be held");
        }

        seat.setStatus("HELD");
        seat.setHeldBy(userId);
        seat.setHeldAt(now);
        seat.setExpiresAt(now.plusMinutes(holdDurationMinutes));
        seat.setBookingId(null);

        Seat updated = seatRepository.save(seat);
        logger.info("Held seat {} (flight {}) for user {} until {}", updated.getSeatNumber(),
                updated.getFlightId(), userId, updated.getExpiresAt());

        try {
            seatEventPublisher.publishSeatHeld(new SeatHeldEvent(updated.getId(), updated.getFlightId(), updated.getSeatNumber(), userId));
        } catch (Exception e) {
            logger.warn("Failed to publish SeatHeldEvent: {}", e.getMessage());
        }

        return mapToSeatResponse(updated, now);
    }

    /**
     * Confirms a seat for a completed booking.
     *
     * <p>An expired hold carries no ownership: it is released here and the seat is
     * booked for the new booking. A hold that is still valid belongs to its
     * passenger, so booking it on behalf of somebody else is rejected. The hold
     * fields are cleared on success, which means hold cleanup can never release a
     * confirmed seat.
     */
    @Override
    public SeatResponse bookSeat(Long seatId, SeatBookRequest request) {
        LocalDateTime now = now();
        logger.info("Booking seat id: {} for booking id: {}", seatId, request.getBookingId());

        Seat seat = seatRepository.findWithLockById(seatId)
                .orElseThrow(() -> new ResourceNotFoundException("Seat not found with id: " + seatId));

        if ("BOOKED".equalsIgnoreCase(seat.getStatus()) || "CHECKED_IN".equalsIgnoreCase(seat.getStatus())) {
            throw new SeatAlreadyBookedException("Seat " + seat.getSeatNumber() + " is already booked or checked in");
        }

        if (seat.hasExpiredHold(now)) {
            releaseHoldOn(seat, now, "expired before the booking was confirmed");
        }

        if (seat.hasActiveHold(now)) {
            Long passengerId = request.getUserId();
            if (passengerId != null && seat.getHeldBy() != null && !passengerId.equals(seat.getHeldBy())) {
                throw new SeatAlreadyBookedException("Seat " + seat.getSeatNumber() + " is held by another passenger");
            }
        }

        seat.setStatus("BOOKED");
        seat.setBookingId(request.getBookingId());
        seat.clearHold();

        Seat updated = seatRepository.save(seat);

        try {
            seatEventPublisher.publishSeatBooked(new SeatBookedEvent(updated.getId(), updated.getFlightId(), updated.getSeatNumber(), updated.getBookingId()));
        } catch (Exception e) {
            logger.warn("Failed to publish SeatBookedEvent: {}", e.getMessage());
        }

        return mapToSeatResponse(updated, now);
    }

    @Override
    public SeatResponse releaseSeat(Long seatId) {
        LocalDateTime now = now();
        logger.info("Releasing seat id: {}", seatId);

        Seat seat = seatRepository.findWithLockById(seatId)
                .orElseThrow(() -> new ResourceNotFoundException("Seat not found with id: " + seatId));

        Long previousBookingId = seat.getBookingId();
        seat.setStatus("AVAILABLE");
        seat.setBookingId(null);
        seat.clearHold();
        Seat updated = seatRepository.save(seat);

        publishSeatReleased(updated, previousBookingId);
        return mapToSeatResponse(updated, now);
    }

    @Override
    public void releaseSeatByBookingId(Long bookingId) {
        seatRepository.findByBookingId(bookingId).ifPresent(seat -> {
            logger.info("Releasing seat {} for booking id {}", seat.getSeatNumber(), bookingId);
            seat.setStatus("AVAILABLE");
            seat.setBookingId(null);
            seat.clearHold();
            seatRepository.save(seat);
            publishSeatReleased(seat, bookingId);
        });
    }

    @Override
    public void markSeatCheckedIn(Long flightId, String seatNumber) {
        seatRepository.findByFlightIdAndSeatNumber(flightId, seatNumber).ifPresent(seat -> {
            logger.info("Marking seat {} checked in for flight id {}", seatNumber, flightId);
            seat.setStatus("CHECKED_IN");
            seat.clearHold();
            seatRepository.save(seat);
        });
    }

    @Override
    public List<SeatResponse> getActiveHolds(Long userId) {
        LocalDateTime now = now();
        releaseExpiredHoldsIn(seatRepository.findExpiredHolds(now), now);

        if (userId == null) {
            return new ArrayList<>();
        }

        return seatRepository.findActiveHoldsByUser(userId, now).stream()
                .map(seat -> mapToSeatResponse(seat, now))
                .collect(Collectors.toList());
    }

    @Override
    public SeatResponse getHoldStatus(Long seatId) {
        LocalDateTime now = now();
        Seat seat = seatRepository.findById(seatId)
                .orElseThrow(() -> new ResourceNotFoundException("Seat not found with id: " + seatId));

        if (seat.hasExpiredHold(now)) {
            releaseHoldOn(seat, now, "expired while its status was checked");
        }

        return mapToSeatResponse(seat, now);
    }

    @Override
    public int releaseExpiredHolds() {
        LocalDateTime now = now();
        List<Seat> expired = seatRepository.findExpiredHolds(now);
        if (expired.isEmpty()) {
            return 0;
        }
        int released = releaseExpiredHoldsIn(expired, now);
        logger.info("Seat hold cleanup released {} expired hold(s)", released);
        return released;
    }

    /**
     * Releases every seat in the given collection whose hold has already expired.
     *
     * @return number of holds released
     */
    private int releaseExpiredHoldsIn(Collection<Seat> candidates, LocalDateTime now) {
        if (candidates == null || candidates.isEmpty()) {
            return 0;
        }
        int released = 0;
        for (Seat seat : candidates) {
            if (seat.hasExpiredHold(now)) {
                releaseHoldOn(seat, now, "expired");
                released++;
            }
        }
        return released;
    }

    /**
     * Puts a single seat back to AVAILABLE because its hold is over.
     */
    private void releaseHoldOn(Seat seat, LocalDateTime now, String reason) {
        Long previousBookingId = seat.getBookingId();
        logger.info("Releasing {} hold on seat {} (flight {}): {}", seat.getStatus(),
                seat.getSeatNumber(), seat.getFlightId(), reason);
        seat.setStatus("AVAILABLE");
        seat.setBookingId(null);
        seat.clearHold();
        seatRepository.save(seat);
        publishSeatReleased(seat, previousBookingId);
    }

    private void publishSeatReleased(Seat seat, Long previousBookingId) {
        try {
            seatEventPublisher.publishSeatReleased(new SeatReleasedEvent(seat.getId(), seat.getFlightId(), seat.getSeatNumber(), previousBookingId));
        } catch (Exception e) {
            logger.warn("Failed to publish SeatReleasedEvent: {}", e.getMessage());
        }
    }

    private SeatResponse mapToSeatResponse(Seat seat, LocalDateTime now) {
        boolean holdActive = seat.hasActiveHold(now);
        Long holdSecondsRemaining = null;
        if (holdActive) {
            long seconds = Duration.between(now, seat.getExpiresAt()).getSeconds();
            holdSecondsRemaining = Math.max(0L, seconds);
        }
        return new SeatResponse(
                seat.getId(),
                seat.getFlightId(),
                seat.getSeatNumber(),
                seat.getSeatClass(),
                seat.getStatus(),
                seat.getBookingId(),
                seat.getCreatedAt(),
                seat.getUpdatedAt(),
                seat.getHeldBy(),
                seat.getHeldAt(),
                seat.getExpiresAt(),
                holdSecondsRemaining,
                now,
                holdActive
        );
    }
}
