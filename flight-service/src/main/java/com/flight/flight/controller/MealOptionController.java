package com.flight.flight.controller;

import com.flight.flight.dto.MealOptionRequest;
import com.flight.flight.dto.MealOptionResponse;
import com.flight.flight.service.MealOptionService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/flights/meals")
@CrossOrigin(origins = "*")
public class MealOptionController {

    private static final Logger logger = LoggerFactory.getLogger(MealOptionController.class);

    @Autowired
    private MealOptionService mealOptionService;

    @PostMapping
    public ResponseEntity<MealOptionResponse> createMealOption(@Valid @RequestBody MealOptionRequest request) {
        logger.info("REST request to create meal option: {}", request.getName());
        MealOptionResponse response = mealOptionService.createMealOption(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<MealOptionResponse>> getAllMealOptions() {
        return ResponseEntity.ok(mealOptionService.getAllMealOptions());
    }

    @GetMapping("/{id}")
    public ResponseEntity<MealOptionResponse> getMealOptionById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(mealOptionService.getMealOptionById(id));
    }

    @GetMapping("/aircraft/{aircraftId}")
    public ResponseEntity<List<MealOptionResponse>> getMealsByAircraft(@PathVariable("aircraftId") Long aircraftId) {
        return ResponseEntity.ok(mealOptionService.getMealOptionsByAircraftId(aircraftId));
    }

    @GetMapping("/flight/{flightId}")
    public ResponseEntity<List<MealOptionResponse>> getMealsByFlight(@PathVariable("flightId") Long flightId) {
        return ResponseEntity.ok(mealOptionService.getMealOptionsForFlight(flightId));
    }

    @PutMapping("/{id}")
    public ResponseEntity<MealOptionResponse> updateMealOption(@PathVariable("id") Long id,
                                                               @Valid @RequestBody MealOptionRequest request) {
        return ResponseEntity.ok(mealOptionService.updateMealOption(id, request));
    }

    @PatchMapping("/{id}/availability")
    public ResponseEntity<MealOptionResponse> toggleAvailability(@PathVariable("id") Long id,
                                                                 @RequestBody(required = false) Map<String, Boolean> body) {
        Boolean available = body != null ? body.get("available") : null;
        return ResponseEntity.ok(mealOptionService.toggleAvailability(id, available));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> deleteMealOption(@PathVariable("id") Long id) {
        mealOptionService.deleteMealOption(id);
        return ResponseEntity.ok(Map.of("message", "Meal option deleted successfully"));
    }
}
