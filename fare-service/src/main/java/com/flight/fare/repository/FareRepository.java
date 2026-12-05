package com.flight.fare.repository;

import com.flight.fare.entity.Fare;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FareRepository extends JpaRepository<Fare, Long> {
    List<Fare> findByFlightId(Long flightId);
    Optional<Fare> findByFlightIdAndClassType(Long flightId, String classType);
    boolean existsByFlightIdAndClassType(Long flightId, String classType);
    boolean existsByFlightId(Long flightId);
}
