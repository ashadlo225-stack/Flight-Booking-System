package com.flight.seat.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;

/**
 * Server side clock and scheduling support for seat holds.
 *
 * <p>All hold expiry decisions are made with the injected {@link Clock} so the
 * two minute lifetime is evaluated against server time (and can be fixed in
 * tests) instead of whatever the browser believes the time is.
 */
@Configuration
@EnableScheduling
public class SeatHoldConfig {

    @Bean
    @ConditionalOnMissingBean(Clock.class)
    public Clock seatClock() {
        return Clock.systemDefaultZone();
    }
}
