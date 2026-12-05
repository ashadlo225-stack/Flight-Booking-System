package com.flight.flight.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Keeps flight-service and fare-service in step.
 *
 * <p>The price of a flight is owned by fare-service (`flight_fare_db.fares`), not by
 * the flights table. Flight-service therefore publishes the price whenever an
 * administrator supplies one, so a flight can never end up without a fare — which is
 * what made the Admin Console show a price of ₹0 for hundreds of flights.</p>
 *
 * <p>All calls go through Eureka (lb://FARE-SERVICE). A failure here is logged and
 * never fails the flight request itself: the flight stays visible with
 * "Fare unavailable" and bookings for it are rejected by booking-service rather than
 * being charged an unverified amount.</p>
 */
@Component
public class FareServiceClient {

    private static final Logger logger = LoggerFactory.getLogger(FareServiceClient.class);

    private static final String FARE_SERVICE_BASE_URL = "lb://FARE-SERVICE/api/fares";

    /** Documented pricing convention: tax 10% of the base fare, discount 5%. */
    private static final BigDecimal TAX_RATE = new BigDecimal("0.10");
    private static final BigDecimal DISCOUNT_RATE = new BigDecimal("0.05");

    private final RestTemplate restTemplate;

    public FareServiceClient(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    /**
     * Creates the flight's ECONOMY fare, or updates it when one already exists.
     *
     * @param flightId  the flight the fare belongs to
     * @param baseFare  the price supplied by the administrator; ignored when null or not positive
     * @return true when fare-service confirmed the write
     */
    /**
     * @return true when a fare exists, false when fare-service confirms none, or null
     *         when fare-service cannot be reached (so callers must not create duplicates).
     */
    public Boolean fareExists(Long flightId) {
        if (flightId == null) {
            return false;
        }
        try {
            FarePayload[] existing = restTemplate.getForObject(
                    FARE_SERVICE_BASE_URL + "/flight/{flightId}", FarePayload[].class, flightId);
            return existing != null && existing.length > 0;
        } catch (HttpClientErrorException.NotFound notFound) {
            return false;
        } catch (Exception e) {
            logger.warn("Could not check fare for flight {}: {}", flightId, e.getMessage());
            return null;
        }
    }

    public boolean syncEconomyFare(Long flightId, BigDecimal baseFare) {
        if (flightId == null || baseFare == null || baseFare.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }

        BigDecimal normalisedBase = baseFare.setScale(2, RoundingMode.HALF_UP);
        BigDecimal tax = normalisedBase.multiply(TAX_RATE).setScale(2, RoundingMode.HALF_UP);
        BigDecimal discount = normalisedBase.multiply(DISCOUNT_RATE).setScale(2, RoundingMode.HALF_UP);

        FarePayload payload = new FarePayload(flightId, "ECONOMY", normalisedBase, tax, discount, "INR");

        try {
            FarePayload[] existing = null;
            try {
                existing = restTemplate.getForObject(
                        FARE_SERVICE_BASE_URL + "/flight/{flightId}", FarePayload[].class, flightId);
            } catch (HttpClientErrorException.NotFound notFound) {
                existing = null;
            }

            if (existing != null && existing.length > 0 && existing[0] != null && existing[0].getId() != null) {
                restTemplate.put(FARE_SERVICE_BASE_URL + "/{id}", payload, existing[0].getId());
                logger.info("Updated fare for flight {} to base {}", flightId, normalisedBase);
            } else {
                restTemplate.postForObject(FARE_SERVICE_BASE_URL, payload, FarePayload.class);
                logger.info("Created fare for flight {} with base {}", flightId, normalisedBase);
            }
            return true;
        } catch (Exception e) {
            logger.error("Could not publish the fare for flight {} ({}): {}",
                    flightId, normalisedBase, e.getMessage());
            return false;
        }
    }
}
