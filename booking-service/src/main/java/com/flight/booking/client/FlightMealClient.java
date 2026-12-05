package com.flight.booking.client;

import com.flight.booking.dto.MealOptionDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

@FeignClient(name = "FLIGHT-SERVICE", contextId = "flightMealClient")
public interface FlightMealClient {

    @GetMapping("/api/flights/meals/flight/{flightId}")
    List<MealOptionDto> getMealsForFlight(@PathVariable("flightId") Long flightId);
}
