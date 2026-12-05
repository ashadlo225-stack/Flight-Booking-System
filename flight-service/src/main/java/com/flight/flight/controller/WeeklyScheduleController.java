package com.flight.flight.controller;

import com.flight.flight.dto.WeeklyScheduleRequest;
import com.flight.flight.dto.WeeklyScheduleResponse;
import com.flight.flight.service.WeeklyScheduleService;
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
@RequestMapping("/api/flights/schedules")
@CrossOrigin(origins = "*")
public class WeeklyScheduleController {

    private static final Logger logger = LoggerFactory.getLogger(WeeklyScheduleController.class);

    @Autowired
    private WeeklyScheduleService weeklyScheduleService;

    @PostMapping
    public ResponseEntity<WeeklyScheduleResponse> createSchedule(@Valid @RequestBody WeeklyScheduleRequest request) {
        logger.info("REST request to create weekly schedule: {}", request.getServiceNumber());
        WeeklyScheduleResponse response = weeklyScheduleService.createSchedule(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<WeeklyScheduleResponse>> getAllSchedules() {
        return ResponseEntity.ok(weeklyScheduleService.getAllSchedules());
    }

    @GetMapping("/{id}")
    public ResponseEntity<WeeklyScheduleResponse> getScheduleById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(weeklyScheduleService.getScheduleById(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<WeeklyScheduleResponse> updateSchedule(@PathVariable("id") Long id,
                                                                 @Valid @RequestBody WeeklyScheduleRequest request) {
        return ResponseEntity.ok(weeklyScheduleService.updateSchedule(id, request));
    }

    @PostMapping("/{id}/generate")
    public ResponseEntity<Map<String, Object>> generateFlights(@PathVariable("id") Long id) {
        int count = weeklyScheduleService.generateFlightsForSchedule(id);
        return ResponseEntity.ok(Map.of(
                "scheduleId", id,
                "generatedFlightsCount", count,
                "message", "Generated " + count + " flights successfully"
        ));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<WeeklyScheduleResponse> updateStatus(@PathVariable("id") Long id,
                                                               @RequestBody Map<String, String> body) {
        String status = body.getOrDefault("status", "ACTIVE");
        return ResponseEntity.ok(weeklyScheduleService.updateScheduleStatus(id, status));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> deleteSchedule(@PathVariable("id") Long id) {
        weeklyScheduleService.deleteSchedule(id);
        return ResponseEntity.ok(Map.of("message", "Schedule deleted successfully"));
    }
}
