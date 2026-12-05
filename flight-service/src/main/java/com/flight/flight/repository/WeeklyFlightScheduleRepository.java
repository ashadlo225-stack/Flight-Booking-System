package com.flight.flight.repository;

import com.flight.flight.entity.WeeklyFlightSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface WeeklyFlightScheduleRepository extends JpaRepository<WeeklyFlightSchedule, Long> {

    List<WeeklyFlightSchedule> findByStatus(String status);

    List<WeeklyFlightSchedule> findByServiceNumber(String serviceNumber);

    List<WeeklyFlightSchedule> findBySourceAndDestination(String source, String destination);
}
