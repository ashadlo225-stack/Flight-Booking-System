package com.flight.seat.service;

import com.flight.seat.dto.*;
import com.flight.seat.entity.Seat;
import com.flight.seat.exception.ResourceNotFoundException;
import com.flight.seat.exception.SeatAlreadyBookedException;
import com.flight.seat.messaging.SeatEventPublisher;
import com.flight.seat.repository.SeatRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SeatServiceImplTest {

    @Mock
    private SeatRepository seatRepository;

    @Mock
    private SeatEventPublisher seatEventPublisher;

    @InjectMocks
    private SeatServiceImpl seatService;

    /** Fixed server clock so the two minute lifetime is deterministic in tests. */
    private static final LocalDateTime SERVER_NOW = LocalDateTime.of(2026, 5, 4, 9, 30, 0);

    private Seat sampleSeat;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(seatService, "clock",
                Clock.fixed(SERVER_NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC));
        ReflectionTestUtils.setField(seatService, "holdDurationMinutes", 2L);

        sampleSeat = new Seat();
        sampleSeat.setId(1L);
        sampleSeat.setFlightId(10L);
        sampleSeat.setSeatNumber("12A");
        sampleSeat.setSeatClass("ECONOMY");
        sampleSeat.setStatus("AVAILABLE");
    }

    private Seat heldSeat(Long userId, LocalDateTime expiresAt) {
        Seat seat = new Seat();
        seat.setId(1L);
        seat.setFlightId(10L);
        seat.setSeatNumber("12A");
        seat.setSeatClass("ECONOMY");
        seat.setStatus("HELD");
        seat.setHeldBy(userId);
        seat.setHeldAt(expiresAt.minusMinutes(2));
        seat.setExpiresAt(expiresAt);
        return seat;
    }

    @Test
    @DisplayName("createSeat - Success creates new seat")
    void testCreateSeat_Success() {
        SeatRequest request = new SeatRequest(10L, "12A", "ECONOMY", "AVAILABLE", null);

        when(seatRepository.existsByFlightIdAndSeatNumber(10L, "12A")).thenReturn(false);
        when(seatRepository.save(any(Seat.class))).thenReturn(sampleSeat);

        SeatResponse response = seatService.createSeat(request);

        assertNotNull(response);
        assertEquals("12A", response.getSeatNumber());
        assertEquals("ECONOMY", response.getSeatClass());
        verify(seatRepository, times(1)).save(any(Seat.class));
    }

    @Test
    @DisplayName("createSeat - Duplicate seat throws SeatAlreadyBookedException")
    void testCreateSeat_Duplicate() {
        SeatRequest request = new SeatRequest(10L, "12A", "ECONOMY", "AVAILABLE", null);

        when(seatRepository.existsByFlightIdAndSeatNumber(10L, "12A")).thenReturn(true);

        assertThrows(SeatAlreadyBookedException.class, () -> seatService.createSeat(request));
        verify(seatRepository, never()).save(any(Seat.class));
    }

    @Test
    @DisplayName("getAllSeats - Returns list of all seats")
    void testGetAllSeats() {
        when(seatRepository.findAll()).thenReturn(Arrays.asList(sampleSeat));

        List<SeatResponse> list = seatService.getAllSeats();

        assertNotNull(list);
        assertEquals(1, list.size());
        assertEquals("12A", list.get(0).getSeatNumber());
    }

    @Test
    @DisplayName("getSeatById - Success returns SeatResponse")
    void testGetSeatById_Success() {
        when(seatRepository.findById(1L)).thenReturn(Optional.of(sampleSeat));

        SeatResponse response = seatService.getSeatById(1L);

        assertNotNull(response);
        assertEquals(1L, response.getId());
    }

    @Test
    @DisplayName("getSeatById - Not found throws ResourceNotFoundException")
    void testGetSeatById_NotFound() {
        when(seatRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> seatService.getSeatById(99L));
    }

    @Test
    @DisplayName("getSeatsByFlightId - Returns seats for flight")
    void testGetSeatsByFlightId() {
        when(seatRepository.findByFlightId(10L)).thenReturn(Arrays.asList(sampleSeat));

        List<SeatResponse> list = seatService.getSeatsByFlightId(10L);

        assertNotNull(list);
        assertEquals(1, list.size());
    }

    // ---------------------------------------------------------------- holds ---

    @Test
    @DisplayName("holdSeat - Success holds available seat and publishes event")
    void testHoldSeat_Success() {
        SeatHoldRequest request = new SeatHoldRequest(50L);

        when(seatRepository.findWithLockById(1L)).thenReturn(Optional.of(sampleSeat));
        when(seatRepository.save(any(Seat.class))).thenReturn(sampleSeat);

        SeatResponse response = seatService.holdSeat(1L, request);

        assertNotNull(response);
        assertEquals("HELD", sampleSeat.getStatus());
        assertEquals(50L, sampleSeat.getHeldBy());
        verify(seatRepository, times(1)).save(sampleSeat);
        verify(seatEventPublisher, times(1)).publishSeatHeld(any());
    }

    @Test
    @DisplayName("holdSeat - a new hold expires exactly two minutes after server time")
    void testHoldSeat_ExpiresAfterTwoMinutes() {
        when(seatRepository.findWithLockById(1L)).thenReturn(Optional.of(sampleSeat));
        when(seatRepository.save(any(Seat.class))).thenReturn(sampleSeat);

        SeatResponse response = seatService.holdSeat(1L, new SeatHoldRequest(50L));

        assertEquals(SERVER_NOW, response.getHeldAt());
        assertEquals(SERVER_NOW.plusMinutes(2), response.getExpiresAt());
        assertEquals(120L, response.getHoldSecondsRemaining(), "countdown must start from 02:00");
        assertEquals(Boolean.TRUE, response.getHoldActive());
        assertEquals(SERVER_NOW, response.getServerTime());
    }

    @Test
    @DisplayName("holdSeat - re-holding the same seat does not restart the countdown")
    void testHoldSeat_DoesNotRestartTimer() {
        LocalDateTime originalExpiry = SERVER_NOW.plusSeconds(100);
        Seat held = heldSeat(50L, originalExpiry);
        when(seatRepository.findWithLockById(1L)).thenReturn(Optional.of(held));

        SeatResponse response = seatService.holdSeat(1L, new SeatHoldRequest(50L));

        assertEquals(originalExpiry, response.getExpiresAt(), "refresh must not buy another two minutes");
        assertEquals(100L, response.getHoldSecondsRemaining());
        verify(seatRepository, never()).save(any(Seat.class));
    }

    @Test
    @DisplayName("holdSeat - seat held by another passenger is rejected")
    void testHoldSeat_RejectedWhileHeldByAnotherPassenger() {
        when(seatRepository.findWithLockById(1L)).thenReturn(Optional.of(heldSeat(99L, SERVER_NOW.plusSeconds(60))));

        assertThrows(SeatAlreadyBookedException.class, () -> seatService.holdSeat(1L, new SeatHoldRequest(50L)));
        verify(seatRepository, never()).save(any(Seat.class));
    }

    @Test
    @DisplayName("holdSeat - another passenger can acquire the seat once the hold expires")
    void testAnotherPassengerTakesOverExpiredHold() {
        Seat expired = heldSeat(99L, SERVER_NOW.minusSeconds(1));
        when(seatRepository.findWithLockById(1L)).thenReturn(Optional.of(expired));
        when(seatRepository.save(any(Seat.class))).thenReturn(expired);

        SeatResponse response = seatService.holdSeat(1L, new SeatHoldRequest(50L));

        assertEquals("HELD", response.getStatus());
        assertEquals(50L, response.getHeldBy(), "the second passenger now owns the hold");
        assertEquals(SERVER_NOW.plusMinutes(2), response.getExpiresAt());
        verify(seatEventPublisher, atLeastOnce()).publishSeatReleased(any());
        verify(seatEventPublisher, times(1)).publishSeatHeld(any());
    }

    @Test
    @DisplayName("holdSeat - Seat not available throws SeatAlreadyBookedException")
    void testHoldSeat_NotAvailable() {
        sampleSeat.setStatus("BOOKED");
        SeatHoldRequest request = new SeatHoldRequest(50L);

        when(seatRepository.findWithLockById(1L)).thenReturn(Optional.of(sampleSeat));

        assertThrows(SeatAlreadyBookedException.class, () -> seatService.holdSeat(1L, request));
    }

    @Test
    @DisplayName("getSeatsByFlightId - an expired hold is released and reported AVAILABLE")
    void testGetSeatsByFlightId_ReleasesExpiredHold() {
        Seat expired = heldSeat(99L, SERVER_NOW.minusSeconds(1));
        when(seatRepository.findByFlightId(10L)).thenReturn(new ArrayList<>(List.of(expired)));
        when(seatRepository.save(any(Seat.class))).thenAnswer(inv -> inv.getArgument(0));

        List<SeatResponse> seats = seatService.getSeatsByFlightId(10L);

        assertEquals(1, seats.size());
        assertEquals("AVAILABLE", seats.get(0).getStatus(), "an expired hold must never look unavailable");
        assertEquals(Boolean.FALSE, seats.get(0).getHoldActive());
        assertNull(seats.get(0).getExpiresAt());
        assertNull(seats.get(0).getHeldBy());
        assertNull(seats.get(0).getHoldSecondsRemaining());
        verify(seatEventPublisher, times(1)).publishSeatReleased(any());
    }

    @Test
    @DisplayName("getAvailableSeatsByFlightId - seats whose hold expired count as available")
    void testGetAvailableSeats_IncludesReleasedHold() {
        Seat expired = heldSeat(99L, SERVER_NOW.minusSeconds(5));
        Seat available = new Seat(2L, 10L, "12B", "ECONOMY", "AVAILABLE", null);
        when(seatRepository.findByFlightId(10L)).thenReturn(new ArrayList<>(List.of(expired, available)));
        when(seatRepository.save(any(Seat.class))).thenAnswer(inv -> inv.getArgument(0));

        List<SeatResponse> seats = seatService.getAvailableSeatsByFlightId(10L);

        assertEquals(2, seats.size());
        assertTrue(seats.stream().allMatch(s -> "AVAILABLE".equals(s.getStatus())));
    }

    @Test
    @DisplayName("getActiveHolds - only live holds of the given passenger are returned")
    void testGetActiveHolds_ReturnsOnlyLiveHolds() {
        Seat live = heldSeat(50L, SERVER_NOW.plusSeconds(90));
        when(seatRepository.findExpiredHolds(SERVER_NOW)).thenReturn(Collections.emptyList());
        when(seatRepository.findActiveHoldsByUser(50L, SERVER_NOW)).thenReturn(List.of(live));

        List<SeatResponse> holds = seatService.getActiveHolds(50L);

        assertEquals(1, holds.size());
        assertEquals(90L, holds.get(0).getHoldSecondsRemaining());
        assertTrue(holds.get(0).getHoldActive());
    }

    @Test
    @DisplayName("getActiveHolds - an expired hold no longer belongs to the passenger")
    void testGetActiveHolds_ExpiredHoldIsGone() {
        Seat expired = heldSeat(50L, SERVER_NOW.minusSeconds(1));
        when(seatRepository.findExpiredHolds(SERVER_NOW)).thenReturn(new ArrayList<>(List.of(expired)));
        when(seatRepository.save(any(Seat.class))).thenAnswer(inv -> inv.getArgument(0));
        when(seatRepository.findActiveHoldsByUser(50L, SERVER_NOW)).thenReturn(Collections.emptyList());

        List<SeatResponse> holds = seatService.getActiveHolds(50L);

        assertTrue(holds.isEmpty());
        assertEquals("AVAILABLE", expired.getStatus());
        // A refreshed page therefore finds no hold and cannot use it for checkout.
        assertNull(expired.getExpiresAt());
    }

    @Test
    @DisplayName("getHoldStatus - expired hold is reported inactive for checkout validation")
    void testGetHoldStatus_ExpiredHoldIsInactive() {
        Seat expired = heldSeat(50L, SERVER_NOW.minusSeconds(1));
        when(seatRepository.findById(1L)).thenReturn(Optional.of(expired));
        when(seatRepository.save(any(Seat.class))).thenAnswer(inv -> inv.getArgument(0));

        SeatResponse status = seatService.getHoldStatus(1L);

        assertEquals(Boolean.FALSE, status.getHoldActive());
        assertNull(status.getHoldSecondsRemaining());
        assertNull(status.getExpiresAt());
        assertEquals("AVAILABLE", status.getStatus());
    }

    @Test
    @DisplayName("releaseExpiredHolds - returns how many holds were cleaned up")
    void testReleaseExpiredHolds() {
        Seat expiredA = heldSeat(50L, SERVER_NOW.minusSeconds(30));
        Seat expiredB = new Seat(3L, 10L, "12C", "ECONOMY", "HELD", null);
        expiredB.setHeldBy(51L);
        expiredB.setExpiresAt(SERVER_NOW.minusSeconds(1));
        when(seatRepository.findExpiredHolds(SERVER_NOW)).thenReturn(new ArrayList<>(List.of(expiredA, expiredB)));
        when(seatRepository.save(any(Seat.class))).thenAnswer(inv -> inv.getArgument(0));

        int released = seatService.releaseExpiredHolds();

        assertEquals(2, released);
        assertEquals("AVAILABLE", expiredA.getStatus());
        assertEquals("AVAILABLE", expiredB.getStatus());
        verify(seatEventPublisher, times(2)).publishSeatReleased(any());
    }

    @Test
    @DisplayName("holdSeat - a legacy HELD row without an expiry is reclaimed instead of blocking the seat")
    void testHoldSeat_ReclaimsLegacyIndefiniteHold() {
        // Rows written by the old implementation: HELD, no heldBy and no expiry, so
        // nothing would ever release them and the seat was stuck for ever.
        Seat legacy = new Seat(1L, 10L, "12A", "ECONOMY", "HELD", null);
        when(seatRepository.findWithLockById(1L)).thenReturn(Optional.of(legacy));
        when(seatRepository.save(any(Seat.class))).thenAnswer(inv -> inv.getArgument(0));

        SeatResponse response = seatService.holdSeat(1L, new SeatHoldRequest(50L));

        assertEquals("HELD", response.getStatus());
        assertEquals(50L, response.getHeldBy());
        assertEquals(SERVER_NOW.plusMinutes(2), response.getExpiresAt());
        verify(seatEventPublisher, atLeastOnce()).publishSeatReleased(any());
    }

    @Test
    @DisplayName("releaseExpiredHolds - reclaims legacy HELD rows that carry no expiry timestamp")
    void testReleaseExpiredHolds_ReclaimsLegacyHold() {
        Seat legacy = new Seat(4L, 10L, "12D", "ECONOMY", "HELD", null);
        when(seatRepository.findExpiredHolds(SERVER_NOW)).thenReturn(new ArrayList<>(List.of(legacy)));
        when(seatRepository.save(any(Seat.class))).thenAnswer(inv -> inv.getArgument(0));

        assertEquals(1, seatService.releaseExpiredHolds());
        assertEquals("AVAILABLE", legacy.getStatus());
        assertNull(legacy.getExpiresAt());
    }

    @Test
    @DisplayName("releaseExpiredHolds - nothing to do returns zero")
    void testReleaseExpiredHolds_NothingExpired() {
        when(seatRepository.findExpiredHolds(SERVER_NOW)).thenReturn(Collections.emptyList());

        assertEquals(0, seatService.releaseExpiredHolds());
        verify(seatRepository, never()).save(any(Seat.class));
    }

    // -------------------------------------------------------------- booking ---

    @Test
    @DisplayName("bookSeat - Success marks seat BOOKED and publishes event")
    void testBookSeat_Success() {
        SeatBookRequest request = new SeatBookRequest(1001L);

        when(seatRepository.findWithLockById(1L)).thenReturn(Optional.of(sampleSeat));
        when(seatRepository.save(any(Seat.class))).thenReturn(sampleSeat);

        SeatResponse response = seatService.bookSeat(1L, request);

        assertNotNull(response);
        assertEquals("BOOKED", sampleSeat.getStatus());
        assertEquals(1001L, sampleSeat.getBookingId());
        verify(seatRepository, times(1)).save(sampleSeat);
        verify(seatEventPublisher, times(1)).publishSeatBooked(any());
    }

    @Test
    @DisplayName("bookSeat - clears hold fields so cleanup can never release a confirmed seat")
    void testBookSeat_ClearsHoldFields() {
        Seat held = heldSeat(50L, SERVER_NOW.plusSeconds(45));
        when(seatRepository.findWithLockById(1L)).thenReturn(Optional.of(held));
        when(seatRepository.save(any(Seat.class))).thenReturn(held);

        seatService.bookSeat(1L, new SeatBookRequest(1001L, 50L));

        assertEquals("BOOKED", held.getStatus());
        assertNull(held.getHeldBy());
        assertNull(held.getHeldAt());
        assertNull(held.getExpiresAt(), "a booked seat must not look like an expiring hold");
        assertEquals(1001L, held.getBookingId());
    }

    @Test
    @DisplayName("bookSeat - confirmation by the holder is allowed, by another passenger rejected")
    void testBookSeat_HoldOwnership() {
        when(seatRepository.findWithLockById(1L)).thenReturn(Optional.of(heldSeat(50L, SERVER_NOW.plusSeconds(45))));
        when(seatRepository.save(any(Seat.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThrows(SeatAlreadyBookedException.class,
                () -> seatService.bookSeat(1L, new SeatBookRequest(1001L, 77L)));

        SeatResponse confirmed = seatService.bookSeat(1L, new SeatBookRequest(1001L, 50L));
        assertEquals("BOOKED", confirmed.getStatus());
    }

    @Test
    @DisplayName("bookSeat - already booked seat throws SeatAlreadyBookedException")
    void testBookSeat_AlreadyBooked() {
        sampleSeat.setStatus("BOOKED");
        when(seatRepository.findWithLockById(1L)).thenReturn(Optional.of(sampleSeat));

        assertThrows(SeatAlreadyBookedException.class,
                () -> seatService.bookSeat(1L, new SeatBookRequest(1001L)));
    }

    @Test
    @DisplayName("releaseSeat - Success releases seat back to AVAILABLE and clears the hold")
    void testReleaseSeat_Success() {
        sampleSeat.setStatus("BOOKED");
        sampleSeat.setBookingId(1001L);

        when(seatRepository.findWithLockById(1L)).thenReturn(Optional.of(sampleSeat));
        when(seatRepository.save(any(Seat.class))).thenReturn(sampleSeat);

        SeatResponse response = seatService.releaseSeat(1L);

        assertNotNull(response);
        assertEquals("AVAILABLE", sampleSeat.getStatus());
        assertNull(sampleSeat.getBookingId());
        assertNull(sampleSeat.getExpiresAt());
        verify(seatRepository, times(1)).save(sampleSeat);
    }

    @Test
    @DisplayName("deleteSeat - Deletes seat record")
    void testDeleteSeat_Success() {
        when(seatRepository.findById(1L)).thenReturn(Optional.of(sampleSeat));

        seatService.deleteSeat(1L);

        verify(seatRepository, times(1)).delete(sampleSeat);
    }

    @Test
    @DisplayName("concurrent holds - two passengers racing for one seat cannot both win")
    void testConcurrentHolds_OnlyOnePassengerWins() throws Exception {
        Seat shared = new Seat();
        shared.setId(1L);
        shared.setFlightId(10L);
        shared.setSeatNumber("12A");
        shared.setSeatClass("ECONOMY");
        shared.setStatus("AVAILABLE");

        Object rowLock = new Object();
        when(seatRepository.findWithLockById(1L))
                .thenAnswer(invocation -> Optional.of(shared));
        when(seatRepository.save(any(Seat.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CyclicBarrier startTogether = new CyclicBarrier(2);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();

        Callable<Void> passenger = () -> {
            startTogether.await();
            // The database row lock serializes the two transactions; the lock is
            // emulated here so the assertion covers the service decision logic.
            synchronized (rowLock) {
                try {
                    seatService.holdSeat(1L, new SeatHoldRequest(Thread.currentThread().getId()));
                    successes.incrementAndGet();
                } catch (SeatAlreadyBookedException e) {
                    conflicts.incrementAndGet();
                }
            }
            return null;
        };

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Void> a = pool.submit(passenger);
            Future<Void> b = pool.submit(passenger);
            a.get();
            b.get();
        } finally {
            pool.shutdownNow();
        }

        assertEquals(1, successes.get(), "exactly one passenger may hold the seat");
        assertEquals(1, conflicts.get(), "the other passenger must be rejected");
        assertEquals("HELD", shared.getStatus());
        assertNotNull(shared.getHeldBy());
        assertEquals(SERVER_NOW.plusMinutes(2), shared.getExpiresAt());
    }
}
