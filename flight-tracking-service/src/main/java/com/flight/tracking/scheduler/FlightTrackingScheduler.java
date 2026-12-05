package com.flight.tracking.scheduler;

import com.flight.tracking.service.FlightTrackingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class FlightTrackingScheduler {

    private static final Logger logger = LoggerFactory.getLogger(FlightTrackingScheduler.class);

    @Autowired
    private FlightTrackingService trackingService;

    /**
     * Executes every 5 minutes (300,000 milliseconds)
     * Queries all flights with status IN_AIR and updates their coordinates via the configured FlightTrackingProvider.
     * Note: Normal 5-minute coordinate updates do NOT send emails.
     */
    @Scheduled(fixedRate = 300000, initialDelay = 10000)
    public void scheduleAirborneTrackingUpdates() {
        logger.info("Triggering scheduled 5-minute airborne flight location updates...");
        trackingService.updateAllInAirFlightsLocation();
    }
}
