package com.flight.flight.service;

import com.flight.flight.dto.MealOptionRequest;
import com.flight.flight.dto.MealOptionResponse;
import com.flight.flight.entity.Flight;
import com.flight.flight.entity.MealOption;
import com.flight.flight.exception.ResourceNotFoundException;
import com.flight.flight.repository.FlightRepository;
import com.flight.flight.repository.MealOptionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional
public class MealOptionServiceImpl implements MealOptionService {

    private static final Logger logger = LoggerFactory.getLogger(MealOptionServiceImpl.class);

    @Autowired
    private MealOptionRepository mealOptionRepository;

    @Autowired
    private FlightRepository flightRepository;

    @Override
    public MealOptionResponse createMealOption(MealOptionRequest request) {
        logger.info("Creating meal option: {}", request.getName());

        MealOption meal = new MealOption();
        meal.setAircraftId(request.getAircraftId());
        meal.setAircraftModel(request.getAircraftModel());
        meal.setName(request.getName().trim());
        meal.setCategory(request.getCategory() != null ? request.getCategory() : "VEGETARIAN");
        meal.setDescription(request.getDescription());
        meal.setDietaryClassification(request.getDietaryClassification());
        meal.setPrice(request.getPrice());
        meal.setComplimentary(request.getIsComplimentary() != null ? request.getIsComplimentary() : false);
        meal.setAvailable(request.getAvailable() != null ? request.getAvailable() : true);
        meal.setInventoryLimit(request.getInventoryLimit());

        MealOption saved = mealOptionRepository.save(meal);
        return mapToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MealOptionResponse> getAllMealOptions() {
        return mealOptionRepository.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public MealOptionResponse getMealOptionById(Long id) {
        MealOption meal = mealOptionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Meal option not found with id: " + id));
        return mapToResponse(meal);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MealOptionResponse> getMealOptionsByAircraftId(Long aircraftId) {
        return mealOptionRepository.findAvailableForAircraft(aircraftId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<MealOptionResponse> getMealOptionsForFlight(Long flightId) {
        Flight flight = flightRepository.findById(flightId)
                .orElseThrow(() -> new ResourceNotFoundException("Flight not found with id: " + flightId));

        List<MealOption> meals;
        if (flight.getAircraftId() != null) {
            meals = mealOptionRepository.findAvailableForAircraft(flight.getAircraftId());
        } else if (flight.getAircraftModel() != null && !flight.getAircraftModel().isBlank()) {
            meals = mealOptionRepository.findAvailableForAircraftModel(flight.getAircraftModel());
        } else {
            meals = mealOptionRepository.findByAvailable(true);
        }

        if (meals.isEmpty()) {
            // fallback to all available generic meals
            meals = mealOptionRepository.findByAvailable(true);
        }

        return meals.stream().map(this::mapToResponse).collect(Collectors.toList());
    }

    @Override
    public MealOptionResponse updateMealOption(Long id, MealOptionRequest request) {
        logger.info("Updating meal option with id: {}", id);

        MealOption meal = mealOptionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Meal option not found with id: " + id));

        meal.setAircraftId(request.getAircraftId());
        meal.setAircraftModel(request.getAircraftModel());
        meal.setName(request.getName().trim());
        meal.setCategory(request.getCategory());
        meal.setDescription(request.getDescription());
        meal.setDietaryClassification(request.getDietaryClassification());
        meal.setPrice(request.getPrice());
        if (request.getIsComplimentary() != null) meal.setComplimentary(request.getIsComplimentary());
        if (request.getAvailable() != null) meal.setAvailable(request.getAvailable());
        meal.setInventoryLimit(request.getInventoryLimit());

        MealOption updated = mealOptionRepository.save(meal);
        return mapToResponse(updated);
    }

    @Override
    public void deleteMealOption(Long id) {
        logger.info("Deleting meal option id: {}", id);
        MealOption meal = mealOptionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Meal option not found with id: " + id));
        mealOptionRepository.delete(meal);
    }

    @Override
    public MealOptionResponse toggleAvailability(Long id, Boolean available) {
        MealOption meal = mealOptionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Meal option not found with id: " + id));
        meal.setAvailable(available != null ? available : !meal.isAvailable());
        return mapToResponse(mealOptionRepository.save(meal));
    }

    private MealOptionResponse mapToResponse(MealOption meal) {
        return new MealOptionResponse(
                meal.getId(),
                meal.getAircraftId(),
                meal.getAircraftModel(),
                meal.getName(),
                meal.getCategory(),
                meal.getDescription(),
                meal.getDietaryClassification(),
                meal.getPrice(),
                meal.isComplimentary(),
                meal.isAvailable(),
                meal.getInventoryLimit(),
                meal.getCreatedAt(),
                meal.getUpdatedAt()
        );
    }
}
