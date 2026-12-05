package com.flight.flight.repository;

import com.flight.flight.entity.Aircraft;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AircraftRepository extends JpaRepository<Aircraft, Long> {

    Optional<Aircraft> findByRegistrationNumber(String registrationNumber);

    boolean existsByRegistrationNumber(String registrationNumber);

    List<Aircraft> findByStatus(String status);

    List<Aircraft> findByModelContainingIgnoreCase(String model);

    /**
     * Server-side search + pagination for the admin aircraft registry. An empty search string
     * matches every record (LIKE '%%'), so the same query serves unfiltered and filtered pages.
     */
    Page<Aircraft> findByModelContainingIgnoreCaseOrRegistrationNumberContainingIgnoreCaseOrAirlineContainingIgnoreCase(
            String model, String registrationNumber, String airline, Pageable pageable);
}
