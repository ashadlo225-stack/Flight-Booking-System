package com.flight.flight.service;

import com.flight.flight.dto.MealOptionRequest;
import com.flight.flight.dto.MealOptionResponse;

import java.util.List;

public interface MealOptionService {
    MealOptionResponse createMealOption(MealOptionRequest request);
    List<MealOptionResponse> getAllMealOptions();
    MealOptionResponse getMealOptionById(Long id);
    List<MealOptionResponse> getMealOptionsByAircraftId(Long aircraftId);
    List<MealOptionResponse> getMealOptionsForFlight(Long flightId);
    MealOptionResponse updateMealOption(Long id, MealOptionRequest request);
    void deleteMealOption(Long id);
    MealOptionResponse toggleAvailability(Long id, Boolean available);
}
