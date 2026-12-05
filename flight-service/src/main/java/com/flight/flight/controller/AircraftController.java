package com.flight.flight.controller;

import com.flight.flight.dto.AircraftPageResponse;
import com.flight.flight.dto.AircraftRequest;
import com.flight.flight.dto.AircraftResponse;
import com.flight.flight.service.AircraftService;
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
@RequestMapping("/api/flights/aircraft")
@CrossOrigin(origins = "*")
public class AircraftController {

    private static final Logger logger = LoggerFactory.getLogger(AircraftController.class);

    @Autowired
    private AircraftService aircraftService;

    @PostMapping
    public ResponseEntity<AircraftResponse> createAircraft(@Valid @RequestBody AircraftRequest request) {
        logger.info("REST request to register aircraft: {}", request.getRegistrationNumber());
        AircraftResponse response = aircraftService.createAircraft(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<AircraftResponse>> getAllAircraft() {
        return ResponseEntity.ok(aircraftService.getAllAircraft());
    }

    /**
     * Paginated and sorted aircraft registry for the admin table. Pagination happens in the
     * database so the browser never downloads the whole fleet.
     */
    @GetMapping("/page")
    public ResponseEntity<AircraftPageResponse> getAircraftPage(
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "5") int size,
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "sort", defaultValue = "latest") String sort) {
        return ResponseEntity.ok(aircraftService.getAircraftPage(page, size, search, sort));
    }

    @GetMapping("/{id}")
    public ResponseEntity<AircraftResponse> getAircraftById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(aircraftService.getAircraftById(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<AircraftResponse> updateAircraft(@PathVariable("id") Long id,
                                                           @Valid @RequestBody AircraftRequest request) {
        return ResponseEntity.ok(aircraftService.updateAircraft(id, request));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<AircraftResponse> updateStatus(@PathVariable("id") Long id,
                                                         @RequestBody Map<String, String> body) {
        String status = body.getOrDefault("status", "ACTIVE");
        return ResponseEntity.ok(aircraftService.updateAircraftStatus(id, status));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> deleteAircraft(@PathVariable("id") Long id) {
        aircraftService.deleteAircraft(id);
        return ResponseEntity.ok(Map.of("message", "Aircraft deleted successfully"));
    }
}
