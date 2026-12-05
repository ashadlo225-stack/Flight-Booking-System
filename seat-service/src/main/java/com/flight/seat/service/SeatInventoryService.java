package com.flight.seat.service;

import com.flight.seat.client.FlightCatalogClient;
import com.flight.seat.dto.AircraftCatalogDto;
import com.flight.seat.dto.FlightCatalogDto;
import com.flight.seat.entity.Seat;
import com.flight.seat.repository.SeatRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Owns the lifecycle of seat inventory.
 *
 * <p>Seats are generated from the flight/aircraft layout, never from a fixed
 * 30-row cabin. Provisioning is idempotent: a flight that already has rows is
 * left untouched, and concurrent provisioners fall back to the rows the winning
 * transaction wrote. Cancelled and completed flights are not provisioned.</p>
 */
@Service
public class SeatInventoryService {

    private static final Logger logger = LoggerFactory.getLogger(SeatInventoryService.class);

    private static final int BATCH_SIZE = 500;

    @Autowired
    private SeatRepository seatRepository;

    @Autowired
    private SeatLayoutPlanner seatLayoutPlanner;

    @Autowired
    private FlightCatalogClient flightCatalogClient;

    /**
     * Returns the flight's inventory, generating it on first use when absent.
     */
    public List<Seat> ensureSeats(Long flightId) {
        List<Seat> existing = seatRepository.findByFlightId(flightId);
        if (!existing.isEmpty()) {
            return existing;
        }

        FlightCatalogDto flight;
        try {
            flight = flightCatalogClient.getFlightById(flightId);
        } catch (Exception e) {
            logger.warn("Could not load flight {} to provision seats: {}", flightId, e.getMessage());
            return existing;
        }
        if (flight == null || isIneligible(flight)) {
            return existing;
        }
        if (flight.getDepartureDate() != null && flight.getDepartureDate().isBefore(LocalDate.now())) {
            // A redelivered event for a historical flight must not create inventory
            // that was intentionally never provisioned.
            return existing;
        }

        AircraftCatalogDto aircraft = null;
        if (flight.getAircraftId() != null) {
            try {
                aircraft = flightCatalogClient.getAircraftById(flight.getAircraftId());
            } catch (Exception e) {
                logger.warn("Could not load aircraft {} for flight {}: {}",
                        flight.getAircraftId(), flightId, e.getMessage());
            }
        }

        List<SeatLayoutPlanner.SeatSeed> plan = seatLayoutPlanner.plan(flight, aircraft);
        if (plan.isEmpty()) {
            return existing;
        }
        return persist(flightId, plan);
    }

    /**
     * Populates every eligible flight that has no seat rows yet. Safe to run on
     * every start: flights that already have inventory are skipped.
     */
    public BackfillResult backfill() {
        BackfillResult result = new BackfillResult();
        List<FlightCatalogDto> flights;
        try {
            flights = flightCatalogClient.getAllFlights();
        } catch (Exception e) {
            logger.warn("Seat backfill skipped: flight service is unavailable ({})", e.getMessage());
            return result;
        }
        if (flights == null || flights.isEmpty()) {
            return result;
        }

        LocalDate today = LocalDate.now();
        for (FlightCatalogDto flight : flights) {
            result.scanned++;
            if (flight == null || flight.getId() == null || isIneligible(flight)) {
                continue;
            }
            if (flight.getDepartureDate() != null && flight.getDepartureDate().isBefore(today)) {
                result.skippedPast++;
                continue;
            }
            if (!seatRepository.findByFlightId(flight.getId()).isEmpty()) {
                result.skippedExisting++;
                continue;
            }

            AircraftCatalogDto aircraft = null;
            if (flight.getAircraftId() != null) {
                try {
                    aircraft = flightCatalogClient.getAircraftById(flight.getAircraftId());
                } catch (Exception e) {
                    logger.warn("Aircraft {} unavailable while backfilling flight {}: {}",
                            flight.getAircraftId(), flight.getId(), e.getMessage());
                }
            }
            List<SeatLayoutPlanner.SeatSeed> plan = seatLayoutPlanner.plan(flight, aircraft);
            if (plan.isEmpty()) {
                continue;
            }
            try {
                persist(flight.getId(), plan);
                result.generated++;
                result.seatsCreated += plan.size();
            } catch (Exception e) {
                logger.warn("Seat generation failed for flight {}: {}", flight.getId(), e.getMessage());
                result.failed++;
            }
        }

        logger.info("Seat inventory backfill: scanned={}, generated={}, seats={}, existing={}, past={}, failed={}",
                result.scanned, result.generated, result.seatsCreated,
                result.skippedExisting, result.skippedPast, result.failed);
        return result;
    }

    public boolean isIneligible(FlightCatalogDto flight) {
        String status = flight.getStatus() != null ? flight.getStatus().toUpperCase() : "";
        return "CANCELLED".equals(status) || "COMPLETED".equals(status);
    }

    private List<Seat> persist(Long flightId, List<SeatLayoutPlanner.SeatSeed> plan) {
        List<Seat> batch = new ArrayList<>(Math.min(BATCH_SIZE, plan.size()));
        int written = 0;
        try {
            for (SeatLayoutPlanner.SeatSeed seed : plan) {
                batch.add(new Seat(null, flightId, seed.getSeatNumber(), seed.getSeatClass(),
                        "AVAILABLE", null));
                if (batch.size() >= BATCH_SIZE) {
                    seatRepository.saveAll(batch);
                    written += batch.size();
                    batch.clear();
                }
            }
            if (!batch.isEmpty()) {
                seatRepository.saveAll(batch);
                written += batch.size();
            }
        } catch (DataIntegrityViolationException e) {
            // Another request provisioned this flight at the same time. The unique
            // (flight_id, seat_number) constraint makes that safe; return its rows.
            logger.info("Seat inventory for flight {} was already being created; reusing it.", flightId);
        }

        logger.info("Provisioned {} seats for flight {} from the configured layout.", written, flightId);
        return seatRepository.findByFlightId(flightId);
    }

    public static class BackfillResult {
        public int scanned;
        public int generated;
        public int seatsCreated;
        public int skippedExisting;
        public int skippedPast;
        public int failed;

        public int getScanned() {
            return scanned;
        }

        public int getGenerated() {
            return generated;
        }

        public int getSeatsCreated() {
            return seatsCreated;
        }

        public int getSkippedExisting() {
            return skippedExisting;
        }

        public int getSkippedPast() {
            return skippedPast;
        }

        public int getFailed() {
            return failed;
        }
    }
}
