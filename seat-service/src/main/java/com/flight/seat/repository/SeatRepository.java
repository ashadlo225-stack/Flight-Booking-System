package com.flight.seat.repository;

import com.flight.seat.entity.Seat;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface SeatRepository extends JpaRepository<Seat, Long> {
    List<Seat> findByFlightId(Long flightId);
    List<Seat> findByFlightIdAndStatus(Long flightId, String status);
    Optional<Seat> findByFlightIdAndSeatNumber(Long flightId, String seatNumber);
    Optional<Seat> findByBookingId(Long bookingId);
    boolean existsByFlightIdAndSeatNumber(Long flightId, String seatNumber);
    void deleteByFlightId(Long flightId);

    /**
     * Loads a seat and takes a write lock on the row (SELECT ... FOR UPDATE) so
     * concurrent hold/book requests for the same seat are serialized by the
     * database and cannot both succeed.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Seat s where s.id = :id")
    Optional<Seat> findWithLockById(@Param("id") Long id);

    /**
     * Every hold that is over: either its two minutes have elapsed, or it was made
     * before holds carried an expiry timestamp at all (indefinite legacy hold).
     * Used by the cleanup task; availability checks additionally expire holds
     * lazily so an expired hold never blocks another passenger.
     */
    @Query("select s from Seat s where s.status = 'HELD' and (s.expiresAt is null or s.expiresAt <= :now)")
    List<Seat> findExpiredHolds(@Param("now") LocalDateTime now);

    /**
     * Holds belonging to one passenger that are still valid.
     */
    @Query("select s from Seat s where s.status = 'HELD' and s.heldBy = :userId and s.expiresAt is not null and s.expiresAt > :now")
    List<Seat> findActiveHoldsByUser(@Param("userId") Long userId, @Param("now") LocalDateTime now);
}
