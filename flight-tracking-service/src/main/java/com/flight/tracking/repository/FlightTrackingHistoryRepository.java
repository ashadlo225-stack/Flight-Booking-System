package com.flight.tracking.repository;

import com.flight.tracking.entity.FlightTrackingHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FlightTrackingHistoryRepository extends JpaRepository<FlightTrackingHistory, Long> {

    List<FlightTrackingHistory> findByFlightIdOrderByRecordedAtAsc(Long flightId);

    List<FlightTrackingHistory> findByFlightNumberOrderByRecordedAtAsc(String flightNumber);
}
