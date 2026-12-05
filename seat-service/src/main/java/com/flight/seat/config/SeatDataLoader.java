package com.flight.seat.config;

import com.flight.seat.service.SeatInventoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Repairs missing inventory for existing flights after a restart.
 *
 * <p>The old initializer created thirty rows for every id between 1 and 300,
 * including ids that were not flights at all. Inventory is now generated from
 * each flight's own aircraft/seat layout and only when the flight has no rows.
 * The work runs on a daemon thread so a large catalogue does not delay the seat
 * service's readiness probe; provisioning is idempotent, so a restart cannot
 * duplicate rows.</p>
 */
@Configuration
public class SeatDataLoader {

    private static final Logger logger = LoggerFactory.getLogger(SeatDataLoader.class);

    @Value("${seat.inventory.backfill-on-startup:true}")
    private boolean backfillOnStartup;

    @Value("${seat.inventory.backfill-delay-ms:15000}")
    private long backfillDelayMs;

    @Bean
    public CommandLineRunner backfillSeatInventory(SeatInventoryService seatInventoryService) {
        return args -> {
            if (!backfillOnStartup) {
                logger.info("Seat inventory backfill on startup is disabled.");
                return;
            }
            Thread worker = new Thread(() -> {
                try {
                    Thread.sleep(Math.max(0, backfillDelayMs));
                    seatInventoryService.backfill();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (Exception e) {
                    logger.warn("Seat inventory backfill did not complete: {}", e.getMessage());
                }
            }, "seat-inventory-backfill");
            worker.setDaemon(true);
            worker.start();
        };
    }
}
