package com.flight.seat.config;

import com.flight.seat.service.SeatService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Background safety net that releases seat holds whose two minute lifetime is over.
 *
 * <p>Cleanup is deliberately not the only enforcement: every availability read and
 * every hold/book request also expires stale holds, so an overdue hold stops
 * blocking other passengers the moment it runs out, even if this task is delayed
 * or the service was restarted.
 */
@Component
public class SeatHoldCleanupScheduler {

    private static final Logger logger = LoggerFactory.getLogger(SeatHoldCleanupScheduler.class);

    @Autowired
    private SeatService seatService;

    @Scheduled(
            fixedDelayString = "${seat.hold.cleanup-interval-ms:15000}",
            initialDelayString = "${seat.hold.cleanup-initial-delay-ms:15000}")
    public void releaseExpiredHolds() {
        try {
            int released = seatService.releaseExpiredHolds();
            if (released > 0) {
                logger.info("Cleanup released {} expired seat hold(s)", released);
            }
        } catch (Exception e) {
            logger.error("Seat hold cleanup failed: {}", e.getMessage(), e);
        }
    }
}
