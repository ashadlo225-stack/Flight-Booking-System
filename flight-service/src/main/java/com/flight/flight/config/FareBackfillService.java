package com.flight.flight.config;

import com.flight.flight.client.FareServiceClient;
import com.flight.flight.entity.Flight;
import com.flight.flight.entity.WeeklyFlightSchedule;
import com.flight.flight.repository.FlightRepository;
import com.flight.flight.repository.WeeklyFlightScheduleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Reconciles flights that were generated while fare-service was still starting up.
 *
 * <p>A schedule can generate hundreds of instances during application start. If
 * fare-service is not registered in Eureka at that exact moment, those flights would
 * remain permanently unpriced. This job only fills a missing ECONOMY fare from the
 * owning schedule's base fare; an existing fare (including an administrator's edit)
 * is never overwritten. It is safe to run repeatedly.</p>
 */
@Component
public class FareBackfillService {

    private static final Logger logger = LoggerFactory.getLogger(FareBackfillService.class);

    @Autowired
    private FlightRepository flightRepository;

    @Autowired
    private WeeklyFlightScheduleRepository scheduleRepository;

    @Autowired
    private FareServiceClient fareServiceClient;

    @Scheduled(initialDelayString = "${flight.fare-backfill.initial-delay-ms:45000}",
            fixedDelayString = "${flight.fare-backfill.fixed-delay-ms:300000}")
    public void backfillMissingFares() {
        int checked = 0;
        int filled = 0;
        int failed = 0;

        for (Flight flight : flightRepository.findAll()) {
            if (flight.getScheduleId() == null || flight.getStatus() == null) {
                continue;
            }
            if (flight.getDepartureDate() != null && flight.getDepartureDate().isBefore(java.time.LocalDate.now())) {
                continue;
            }
            String status = flight.getStatus().toUpperCase();
            if ("CANCELLED".equals(status) || "COMPLETED".equals(status)) {
                continue;
            }
            checked++;
            Boolean exists = fareServiceClient.fareExists(flight.getId());
            if (exists == null) {
                // Fare-service unavailable: stop this pass instead of spamming every row.
                logger.info("Fare backfill paused: fare-service is not reachable.");
                return;
            }
            if (Boolean.TRUE.equals(exists)) {
                continue;
            }

            WeeklyFlightSchedule schedule = scheduleRepository.findById(flight.getScheduleId()).orElse(null);
            BigDecimal baseFare = schedule != null ? schedule.getBaseFare() : null;
            if (baseFare == null || baseFare.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            if (fareServiceClient.syncEconomyFare(flight.getId(), baseFare)) {
                filled++;
            } else {
                failed++;
            }
        }

        if (filled > 0 || failed > 0) {
            logger.info("Fare backfill: checked={}, filled={}, failed={}", checked, filled, failed);
        }
    }
}
