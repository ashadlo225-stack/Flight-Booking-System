package com.flight.tracking.repository;

import com.flight.tracking.entity.FlightStatus;
import com.flight.tracking.entity.FlightTracking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FlightTrackingRepository extends JpaRepository<FlightTracking, Long> {

    Optional<FlightTracking> findByFlightNumber(String flightNumber);

    Optional<FlightTracking> findByFlightId(Long flightId);

    List<FlightTracking> findByStatus(FlightStatus status);

    List<FlightTracking> findByStatusIn(List<FlightStatus> statuses);

    boolean existsByFlightNumber(String flightNumber);
}
