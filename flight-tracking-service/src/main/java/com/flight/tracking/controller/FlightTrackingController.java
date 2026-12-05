package com.flight.tracking.controller;

import com.flight.tracking.dto.*;
import com.flight.tracking.entity.FlightStatus;
import com.flight.tracking.service.FlightTrackingService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping({"/api/flight-tracking", "/flight-tracking"})
public class FlightTrackingController {

    @Autowired
    private FlightTrackingService trackingService;

    // ==========================================
    // PUBLIC ENDPOINTS (NO JWT REQUIRED)
    // ==========================================

    @GetMapping("/flight-number/{flightNumber}")
    public ResponseEntity<FlightTrackingResponse> getTrackingByFlightNumber(@PathVariable String flightNumber) {
        FlightTrackingResponse response = trackingService.getTrackingByFlightNumber(flightNumber);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/flight/{flightId}")
    public ResponseEntity<FlightTrackingResponse> getTrackingByFlightId(@PathVariable Long flightId) {
        FlightTrackingResponse response = trackingService.getTrackingByFlightId(flightId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/flight-number/{flightNumber}/location")
    public ResponseEntity<Map<String, Object>> getFlightLocation(@PathVariable String flightNumber) {
        FlightTrackingResponse response = trackingService.getLatestLocation(flightNumber);
        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("message", "Latest flight location retrieved successfully");
        result.put("data", response);
        result.put("timestamp", LocalDateTime.now());
        return ResponseEntity.ok(result);
    }

    @GetMapping("/{flightId}/history")
    public ResponseEntity<FlightHistoryResponse> getTrackingHistory(@PathVariable Long flightId) {
        FlightHistoryResponse response = trackingService.getTrackingHistory(flightId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/status/{status}")
    public ResponseEntity<List<FlightTrackingResponse>> getTrackingByStatus(@PathVariable FlightStatus status) {
        List<FlightTrackingResponse> list = trackingService.getTrackingByStatus(status);
        return ResponseEntity.ok(list);
    }

    @GetMapping("/active")
    public ResponseEntity<List<FlightTrackingResponse>> getActiveFlights() {
        List<FlightTrackingResponse> list = trackingService.getActiveFlights();
        return ResponseEntity.ok(list);
    }

    @GetMapping("/{id}")
    public ResponseEntity<FlightTrackingResponse> getTrackingById(@PathVariable Long id) {
        FlightTrackingResponse response = trackingService.getTrackingById(id);
        return ResponseEntity.ok(response);
    }

    // ==========================================
    // PROTECTED OPERATIONAL ENDPOINTS (STAFF / ADMIN ONLY)
    // ==========================================

    @PostMapping
    public ResponseEntity<FlightTrackingResponse> createTracking(
            @Valid @RequestBody FlightTrackingRequest request,
            @RequestHeader(value = "X-User-Role", required = false, defaultValue = "ADMIN") String requestingRole) {
        FlightTrackingResponse response = trackingService.createTracking(request, requestingRole);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @PatchMapping("/{trackingId}/status")
    public ResponseEntity<FlightTrackingResponse> updateStatus(
            @PathVariable Long trackingId,
            @Valid @RequestBody StatusUpdateDTO dto,
            @RequestHeader(value = "X-User-Role", required = false, defaultValue = "ADMIN") String requestingRole) {
        FlightTrackingResponse response = trackingService.updateStatus(trackingId, dto, requestingRole);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{trackingId}/location")
    public ResponseEntity<FlightTrackingResponse> updateLocation(
            @PathVariable Long trackingId,
            @RequestBody LocationUpdateDTO dto,
            @RequestHeader(value = "X-User-Role", required = false, defaultValue = "ADMIN") String requestingRole) {
        FlightTrackingResponse response = trackingService.updateLocation(trackingId, dto, requestingRole);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{trackingId}/delay")
    public ResponseEntity<FlightTrackingResponse> addDelay(
            @PathVariable Long trackingId,
            @Valid @RequestBody DelayUpdateDTO dto,
            @RequestHeader(value = "X-User-Role", required = false, defaultValue = "ADMIN") String requestingRole) {
        FlightTrackingResponse response = trackingService.addDelay(trackingId, dto, requestingRole);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{trackingId}/gate")
    public ResponseEntity<FlightTrackingResponse> updateGate(
            @PathVariable Long trackingId,
            @Valid @RequestBody GateUpdateDTO dto,
            @RequestHeader(value = "X-User-Role", required = false, defaultValue = "ADMIN") String requestingRole) {
        FlightTrackingResponse response = trackingService.updateGate(trackingId, dto, requestingRole);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{trackingId}/depart")
    public ResponseEntity<FlightTrackingResponse> markDeparted(
            @PathVariable Long trackingId,
            @RequestHeader(value = "X-User-Role", required = false, defaultValue = "ADMIN") String requestingRole) {
        FlightTrackingResponse response = trackingService.markDeparted(trackingId, requestingRole);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{trackingId}/land")
    public ResponseEntity<FlightTrackingResponse> markLanded(
            @PathVariable Long trackingId,
            @RequestHeader(value = "X-User-Role", required = false, defaultValue = "ADMIN") String requestingRole) {
        FlightTrackingResponse response = trackingService.markLanded(trackingId, requestingRole);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{trackingId}/cancel")
    public ResponseEntity<FlightTrackingResponse> cancelFlight(
            @PathVariable Long trackingId,
            @RequestBody(required = false) Map<String, String> body,
            @RequestHeader(value = "X-User-Role", required = false, defaultValue = "ADMIN") String requestingRole) {
        String reason = body != null ? body.getOrDefault("reason", "Operational constraints") : "Operational constraints";
        FlightTrackingResponse response = trackingService.cancelFlight(trackingId, reason, requestingRole);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/sync-now")
    public ResponseEntity<Map<String, String>> syncLiveLocationsNow(
            @RequestHeader(value = "X-User-Role", required = false, defaultValue = "ADMIN") String requestingRole) {
        trackingService.updateAllInAirFlightsLocation();
        return ResponseEntity.ok(Map.of("message", "5-minute airborne tracking cycle executed successfully"));
    }
}
