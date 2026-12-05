package com.flight.seat.client;

import com.flight.seat.dto.AircraftCatalogDto;
import com.flight.seat.dto.FlightCatalogDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/**
 * Read-only catalogue lookup used to build seat inventory from the aircraft's
 * persisted layout rather than from a generic hard-coded cabin.
 */
@FeignClient(name = "FLIGHT-SERVICE")
public interface FlightCatalogClient {

    @GetMapping("/api/flights")
    List<FlightCatalogDto> getAllFlights();

    @GetMapping("/api/flights/{id}")
    FlightCatalogDto getFlightById(@PathVariable("id") Long id);

    @GetMapping("/api/flights/aircraft/{id}")
    AircraftCatalogDto getAircraftById(@PathVariable("id") Long id);
}
