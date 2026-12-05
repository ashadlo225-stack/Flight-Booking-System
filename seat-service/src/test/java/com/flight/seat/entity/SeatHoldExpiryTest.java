package com.flight.seat.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Entity level guarantees behind the two minute hold: only a seat that is
 * actually HELD with a passed expiry timestamp may be released by expiry
 * handling, which is what keeps confirmed bookings safe.
 */
class SeatHoldExpiryTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 5, 4, 10, 0, 0);

    @Test
    @DisplayName("a HELD seat with a passed expiry is an expired hold")
    void heldSeatWithPassedExpiryIsExpired() {
        Seat seat = new Seat(1L, 10L, "1A", "ECONOMY", "HELD", null);
        seat.setExpiresAt(NOW.minusSeconds(1));

        assertTrue(seat.hasExpiredHold(NOW));
        assertFalse(seat.hasActiveHold(NOW));
    }

    @Test
    @DisplayName("a HELD seat inside its window has an active hold")
    void heldSeatInsideWindowIsActive() {
        Seat seat = new Seat(1L, 10L, "1A", "ECONOMY", "HELD", null);
        seat.setHeldAt(NOW);
        seat.setExpiresAt(NOW.plusMinutes(2));

        assertTrue(seat.hasActiveHold(NOW));
        assertFalse(seat.hasExpiredHold(NOW));
    }

    @Test
    @DisplayName("a BOOKED seat is never seen as an expired hold, even with a stale timestamp")
    void bookedSeatIsNeverAnExpiredHold() {
        Seat seat = new Seat(1L, 10L, "1A", "ECONOMY", "BOOKED", 1001L);
        seat.setExpiresAt(NOW.minusHours(1));

        assertFalse(seat.hasExpiredHold(NOW), "hold cleanup must never release a confirmed seat");
        assertFalse(seat.hasActiveHold(NOW));
        assertFalse(seat.getStatus().equals("HELD"));
    }

    @Test
    @DisplayName("a CHECKED_IN seat is never released by hold cleanup")
    void checkedInSeatIsNeverAnExpiredHold() {
        Seat seat = new Seat(1L, 10L, "1A", "ECONOMY", "CHECKED_IN", 1001L);
        seat.setExpiresAt(NOW.minusHours(2));

        assertFalse(seat.hasExpiredHold(NOW));
    }

    @Test
    @DisplayName("a HELD seat without an expiry timestamp is a stale hold and is reclaimed")
    void heldSeatWithoutExpiryIsReclaimed() {
        // Leftovers of the old indefinite hold implementation: no expiry was ever
        // written, so nothing would ever release them.
        Seat seat = new Seat(1L, 10L, "1A", "ECONOMY", "HELD", null);

        assertTrue(seat.hasExpiredHold(NOW));
        assertFalse(seat.hasActiveHold(NOW));
    }

    @Test
    @DisplayName("clearHold removes every hold field")
    void clearHoldResetsHoldState() {
        Seat seat = new Seat(1L, 10L, "1A", "ECONOMY", "HELD", null);
        seat.setHeldBy(7L);
        seat.setHeldAt(NOW);
        seat.setExpiresAt(NOW.plusMinutes(2));

        seat.clearHold();

        assertNullSafe(seat);
    }

    private void assertNullSafe(Seat seat) {
        assertFalse(seat.hasActiveHold(NOW));
        org.junit.jupiter.api.Assertions.assertNull(seat.getHeldBy());
        org.junit.jupiter.api.Assertions.assertNull(seat.getHeldAt());
        org.junit.jupiter.api.Assertions.assertNull(seat.getExpiresAt());
        // Note: callers also move the status off HELD, because a HELD seat without
        // any expiry timestamp is deliberately treated as a reclaimable hold.
    }
}
