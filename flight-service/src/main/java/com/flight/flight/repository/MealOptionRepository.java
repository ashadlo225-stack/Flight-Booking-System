package com.flight.flight.repository;

import com.flight.flight.entity.MealOption;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MealOptionRepository extends JpaRepository<MealOption, Long> {

    List<MealOption> findByAircraftId(Long aircraftId);

    List<MealOption> findByAvailable(Boolean available);

    @Query("SELECT m FROM MealOption m WHERE m.available = true AND (m.aircraftId = :aircraftId OR m.aircraftId IS NULL)")
    List<MealOption> findAvailableForAircraft(@Param("aircraftId") Long aircraftId);

    @Query("SELECT m FROM MealOption m WHERE m.available = true AND (m.aircraftModel = :aircraftModel OR m.aircraftModel IS NULL OR m.aircraftId IS NULL)")
    List<MealOption> findAvailableForAircraftModel(@Param("aircraftModel") String aircraftModel);

    List<MealOption> findByCategory(String category);
}
