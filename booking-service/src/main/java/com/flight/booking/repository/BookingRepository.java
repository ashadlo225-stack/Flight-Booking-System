package com.flight.booking.repository;

import com.flight.booking.entity.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {
	Optional<Booking> findByBookingReference(String bookingReference);

	List<Booking> findByUserId(Long userId);

	List<Booking> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);

	List<Booking> findByFlightId(Long flightId);

	List<Booking> findByFlightIdAndBookingStatus(Long flightId, String bookingStatus);

	boolean existsByBookingReference(String bookingReference);

	List<Booking> findByCancellationStatus(String cancellationStatus);

	List<Booking> findByCancellationStatusIn(List<String> statuses);

	List<Booking> findByBookingStatus(String bookingStatus);
}
