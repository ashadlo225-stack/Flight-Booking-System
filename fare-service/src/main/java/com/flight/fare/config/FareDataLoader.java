package com.flight.fare.config;

import com.flight.fare.entity.Fare;
import com.flight.fare.repository.FareRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;

/**
 * Seeds the demonstration fares used by the sample flights (flight ids 1..6).
 *
 * <p>This runner is idempotent per flight: a fare is only inserted for a flight
 * that currently has no fare row at all. It deliberately does not use
 * {@code count() == 0} as its guard, because a single deleted fare used to leave
 * that flight (and therefore the Admin Console "Base price" column and the
 * fare-service lookup for it) permanently without a price.</p>
 */
@Configuration
public class FareDataLoader {

    private static final Logger logger = LoggerFactory.getLogger(FareDataLoader.class);

    @Bean
    public CommandLineRunner loadSampleFares(FareRepository fareRepository) {
        return args -> {
            logger.info("Checking sample fares in flight_fare_db...");

            seedIfMissing(fareRepository, 1L, "4500.00", "500.00", "200.00");
            seedIfMissing(fareRepository, 2L, "5200.00", "600.00", "300.00");
            seedIfMissing(fareRepository, 3L, "3800.00", "450.00", "150.00");
            seedIfMissing(fareRepository, 4L, "4200.00", "480.00", "250.00");
            seedIfMissing(fareRepository, 5L, "6000.00", "700.00", "400.00");
            seedIfMissing(fareRepository, 6L, "3500.00", "400.00", "100.00");
        };
    }

    private void seedIfMissing(FareRepository fareRepository, Long flightId, String base, String tax, String discount) {
        if (fareRepository.existsByFlightId(flightId)) {
            logger.debug("Fare for flight id {} already exists. Skipping.", flightId);
            return;
        }

        BigDecimal baseFare = new BigDecimal(base);
        BigDecimal discountAmount = new BigDecimal(discount);
        BigDecimal finalFare = baseFare.add(new BigDecimal(tax)).subtract(discountAmount);

        Fare fare = new Fare(null, flightId, "ECONOMY", baseFare, new BigDecimal(tax), discountAmount, finalFare, "INR");
        fareRepository.save(fare);
        logger.info("Seeded missing sample fare for flight id {} (base {}, final {}).", flightId, baseFare, finalFare);
    }
}
