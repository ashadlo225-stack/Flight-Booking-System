package com.flight.flight.service;

import com.flight.flight.client.FareServiceClient;
import com.flight.flight.dto.WeeklyScheduleRequest;
import com.flight.flight.dto.WeeklyScheduleResponse;
import com.flight.flight.entity.Flight;
import com.flight.flight.entity.WeeklyFlightSchedule;
import com.flight.flight.exception.InvalidFlightException;
import com.flight.flight.exception.ResourceNotFoundException;
import com.flight.flight.messaging.FlightCreatedEvent;
import com.flight.flight.messaging.FlightEventPublisher;
import com.flight.flight.repository.FlightRepository;
import com.flight.flight.repository.WeeklyFlightScheduleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional
public class WeeklyScheduleServiceImpl implements WeeklyScheduleService {

    private static final Logger logger = LoggerFactory.getLogger(WeeklyScheduleServiceImpl.class);

    private static final java.util.Set<String> SCHEDULE_STATUSES =
            java.util.Set.of("ACTIVE", "PAUSED", "CANCELLED");

    @Autowired
    private WeeklyFlightScheduleRepository scheduleRepository;

    @Autowired
    private FlightRepository flightRepository;

    @Autowired
    private FlightEventPublisher flightEventPublisher;

    @Autowired
    private FareServiceClient fareServiceClient;

    @Override
    public WeeklyScheduleResponse createSchedule(WeeklyScheduleRequest request) {
        logger.info("Creating weekly schedule for service: {}", request.getServiceNumber());

        validateScheduleRequest(request);
        ensureNoDuplicateSchedule(request, null);

        WeeklyFlightSchedule schedule = new WeeklyFlightSchedule();
        schedule.setServiceNumber(request.getServiceNumber().trim().toUpperCase());
        schedule.setAirline(request.getAirline() != null ? request.getAirline() : "SkyWings Airlines");
        schedule.setSource(request.getSource().trim().toUpperCase());
        schedule.setDestination(request.getDestination().trim().toUpperCase());
        schedule.setDepartureTime(request.getDepartureTime());
        schedule.setArrivalTime(request.getArrivalTime());
        schedule.setDuration(request.getDuration() != null ? request.getDuration() : calculateDuration(request.getDepartureTime(), request.getArrivalTime()));
        schedule.setAircraftId(request.getAircraftId());
        schedule.setAircraftModel(request.getAircraftModel());
        schedule.setRegistrationNumber(request.getRegistrationNumber());
        schedule.setBaseFare(request.getBaseFare());
        schedule.setTotalSeats(request.getTotalSeats());
        schedule.setOperatingDays(request.getOperatingDays().toUpperCase());
        schedule.setStartDate(request.getStartDate());
        schedule.setEndDate(request.getEndDate());
        schedule.setStatus(normalizeStatus(request.getStatus()));
        schedule.setExcludedDates(request.getExcludedDates());

        WeeklyFlightSchedule saved = scheduleRepository.save(schedule);

        if (Boolean.TRUE.equals(request.getGenerateFlightsNow())) {
            generateFlightsForSchedule(saved.getId());
        }

        return mapToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WeeklyScheduleResponse> getAllSchedules() {
        return scheduleRepository.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public WeeklyScheduleResponse getScheduleById(Long id) {
        WeeklyFlightSchedule schedule = scheduleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Weekly schedule not found with id: " + id));
        return mapToResponse(schedule);
    }

    @Override
    public WeeklyScheduleResponse updateSchedule(Long id, WeeklyScheduleRequest request) {
        logger.info("Updating weekly schedule id: {}", id);

        WeeklyFlightSchedule schedule = scheduleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Weekly schedule not found with id: " + id));

        validateScheduleRequest(request);
        ensureNoDuplicateSchedule(request, id);

        schedule.setServiceNumber(request.getServiceNumber().trim().toUpperCase());
        if (request.getAirline() != null) schedule.setAirline(request.getAirline());
        schedule.setSource(request.getSource().trim().toUpperCase());
        schedule.setDestination(request.getDestination().trim().toUpperCase());
        schedule.setDepartureTime(request.getDepartureTime());
        schedule.setArrivalTime(request.getArrivalTime());
        if (request.getDuration() != null) schedule.setDuration(request.getDuration());
        schedule.setAircraftId(request.getAircraftId());
        schedule.setAircraftModel(request.getAircraftModel());
        schedule.setRegistrationNumber(request.getRegistrationNumber());
        schedule.setBaseFare(request.getBaseFare());
        schedule.setTotalSeats(request.getTotalSeats());
        schedule.setOperatingDays(request.getOperatingDays().toUpperCase());
        schedule.setStartDate(request.getStartDate());
        schedule.setEndDate(request.getEndDate());
        if (request.getStatus() != null) schedule.setStatus(normalizeStatus(request.getStatus()));
        schedule.setExcludedDates(request.getExcludedDates());

        WeeklyFlightSchedule updated = scheduleRepository.save(schedule);

        if (Boolean.TRUE.equals(request.getGenerateFlightsNow())) {
            generateFlightsForSchedule(updated.getId());
        }

        return mapToResponse(updated);
    }

    @Override
    public void deleteSchedule(Long id) {
        logger.info("Deleting weekly schedule id: {}", id);
        WeeklyFlightSchedule schedule = scheduleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Weekly schedule not found with id: " + id));
        scheduleRepository.delete(schedule);
    }

    @Override
    public WeeklyScheduleResponse updateScheduleStatus(Long id, String status) {
        WeeklyFlightSchedule schedule = scheduleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Weekly schedule not found with id: " + id));
        schedule.setStatus(normalizeStatus(status));
        return mapToResponse(scheduleRepository.save(schedule));
    }

    @Override
    public int generateFlightsForSchedule(Long scheduleId) {
        WeeklyFlightSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResourceNotFoundException("Weekly schedule not found with id: " + scheduleId));

        if (!"ACTIVE".equalsIgnoreCase(schedule.getStatus())) {
            logger.info("Schedule {} is not ACTIVE. Skipping generation.", scheduleId);
            return 0;
        }

        Set<String> operatingDays = Arrays.stream(schedule.getOperatingDays().split(","))
                .map(String::trim)
                .map(String::toUpperCase)
                .collect(Collectors.toSet());

        Set<String> excluded = new HashSet<>();
        if (schedule.getExcludedDates() != null && !schedule.getExcludedDates().isBlank()) {
            excluded = Arrays.stream(schedule.getExcludedDates().split(","))
                    .map(String::trim)
                    .collect(Collectors.toSet());
        }

        int count = 0;
        // Never create an instance for a departure that has already happened. Historical flights
        // (and the bookings attached to them) are left untouched; generation only moves forward.
        LocalDate today = LocalDate.now();
        LocalDate current = schedule.getStartDate().isBefore(today) ? today : schedule.getStartDate();
        LocalDate end = schedule.getEndDate();
        DateTimeFormatter codeFormatter = DateTimeFormatter.ofPattern("yyMMdd");

        while (!current.isAfter(end)) {
            String dayName = current.getDayOfWeek().name();
            String dateStr = current.toString();
            boolean departureStillAhead = !LocalDateTime.of(current, schedule.getDepartureTime())
                    .isBefore(LocalDateTime.now());

            if (operatingDays.contains(dayName) && !excluded.contains(dateStr) && departureStillAhead) {
                // Check if flight already generated for this schedule on this date
                if (!flightRepository.existsByScheduleIdAndDepartureDate(schedule.getId(), current)) {
                    String instanceFlightNum = schedule.getServiceNumber() + "-" + current.format(codeFormatter);

                    // Ensure unique flight number
                    if (!flightRepository.existsByFlightNumber(instanceFlightNum)) {
                        Flight flight = new Flight();
                        flight.setFlightNumber(instanceFlightNum);
                        flight.setAirline(schedule.getAirline());
                        flight.setSource(schedule.getSource());
                        flight.setDestination(schedule.getDestination());
                        flight.setDepartureDate(current);
                        flight.setDepartureTime(schedule.getDepartureTime());
                        flight.setArrivalDate(schedule.getArrivalTime().isBefore(schedule.getDepartureTime()) ? current.plusDays(1) : current);
                        flight.setArrivalTime(schedule.getArrivalTime());
                        flight.setDuration(schedule.getDuration());
                        flight.setTotalSeats(schedule.getTotalSeats());
                        flight.setAvailableSeats(schedule.getTotalSeats());
                        flight.setStatus("SCHEDULED");
                        flight.setAircraftId(schedule.getAircraftId());
                        flight.setAircraftModel(schedule.getAircraftModel());
                        flight.setRegistrationNumber(schedule.getRegistrationNumber());
                        flight.setScheduleId(schedule.getId());

                        Flight saved = flightRepository.save(flight);
                        count++;

                        // Every generated instance inherits the schedule's configured base fare.
                        // Without this the instance had no fare at all, which is how the Admin
                        // Console ended up showing a base price of ₹0 for hundreds of flights.
                        if (!fareServiceClient.syncEconomyFare(saved.getId(), schedule.getBaseFare())) {
                            logger.warn("Generated flight {} without a fare in fare-service (schedule {}).",
                                    saved.getFlightNumber(), schedule.getServiceNumber());
                        }

                        try {
                            flightEventPublisher.publishFlightCreated(new FlightCreatedEvent(
                                    saved.getId(),
                                    saved.getFlightNumber(),
                                    saved.getAirline(),
                                    saved.getSource(),
                                    saved.getDestination(),
                                    saved.getDepartureDate(),
                                    saved.getDepartureTime(),
                                    saved.getArrivalTime(),
                                    saved.getTotalSeats(),
                                    saved.getAvailableSeats(),
                                    saved.getStatus()
                            ));
                        } catch (Exception e) {
                            logger.warn("Failed to publish flight event for generated flight: {}", e.getMessage());
                        }
                    }
                }
            }
            current = current.plusDays(1);
        }

        logger.info("Generated {} new flight instances for schedule {}", count, schedule.getServiceNumber());
        return count;
    }

    private void validateScheduleRequest(WeeklyScheduleRequest request) {
        if (request.getSource().trim().equalsIgnoreCase(request.getDestination().trim())) {
            throw new InvalidFlightException("Source and destination cannot be identical");
        }
        if (request.getStartDate().isAfter(request.getEndDate())) {
            throw new InvalidFlightException("Schedule start date cannot be after end date");
        }
        if (request.getOperatingDays() == null || request.getOperatingDays().isBlank()) {
            throw new InvalidFlightException("At least one operating day must be selected");
        }
        if (request.getDepartureTime().equals(request.getArrivalTime())) {
            throw new InvalidFlightException("Departure and arrival time cannot be identical");
        }
        normalizeStatus(request.getStatus());
    }

    private String normalizeStatus(String status) {
        String normalized = status != null ? status.trim().toUpperCase() : "ACTIVE";
        if (!SCHEDULE_STATUSES.contains(normalized)) {
            throw new InvalidFlightException(
                    "Unknown schedule status '" + status + "'. Use ACTIVE, PAUSED or CANCELLED.");
        }
        return normalized;
    }

    /**
     * Rejects an exact duplicate recurring service. The same service number may be used for a
     * different route or validity window (for example a later season), but a second identical
     * schedule would generate the same dated instances twice.
     */
    private void ensureNoDuplicateSchedule(WeeklyScheduleRequest request, Long currentId) {
        String serviceNumber = request.getServiceNumber().trim().toUpperCase();
        String source = request.getSource().trim().toUpperCase();
        String destination = request.getDestination().trim().toUpperCase();
        java.util.Set<String> days = Arrays.stream(request.getOperatingDays().split(","))
                .map(String::trim)
                .map(String::toUpperCase)
                .filter(day -> !day.isBlank())
                .collect(Collectors.toSet());

        for (WeeklyFlightSchedule existing : scheduleRepository.findByServiceNumber(serviceNumber)) {
            if (currentId != null && currentId.equals(existing.getId())) {
                continue;
            }
            java.util.Set<String> existingDays = existing.getOperatingDays() == null
                    ? java.util.Set.of()
                    : Arrays.stream(existing.getOperatingDays().split(","))
                        .map(String::trim).map(String::toUpperCase).filter(d -> !d.isBlank())
                        .collect(Collectors.toSet());
            boolean sameWindow = java.util.Objects.equals(existing.getStartDate(), request.getStartDate())
                    && java.util.Objects.equals(existing.getEndDate(), request.getEndDate());
            boolean overlappingWindow = existing.getStartDate() != null && existing.getEndDate() != null
                    && !request.getStartDate().isAfter(existing.getEndDate())
                    && !request.getEndDate().isBefore(existing.getStartDate());
            boolean sameRouteAndTiming = source.equalsIgnoreCase(existing.getSource())
                    && destination.equalsIgnoreCase(existing.getDestination())
                    && java.util.Objects.equals(existing.getDepartureTime(), request.getDepartureTime())
                    && java.util.Objects.equals(existing.getArrivalTime(), request.getArrivalTime());
            // An overlapping renewal of the same service would generate the same dated
            // instances twice. Comparing the validity windows (not only exact equality)
            // catches that while still allowing a genuinely separate season.
            if ((sameWindow || overlappingWindow) && sameRouteAndTiming && existingDays.equals(days)) {
                throw new InvalidFlightException(
                        "An identical weekly schedule already exists for service " + serviceNumber
                                + " in the requested date range.");
            }
        }
    }

    private String calculateDuration(java.time.LocalTime departure, java.time.LocalTime arrival) {
        if (departure == null || arrival == null) return "02:00";
        long minutes = java.time.Duration.between(departure, arrival).toMinutes();
        if (minutes < 0) minutes += 24 * 60;
        return String.format("%02d:%02d", minutes / 60, minutes % 60);
    }

    private WeeklyScheduleResponse mapToResponse(WeeklyFlightSchedule schedule) {
        WeeklyScheduleResponse resp = new WeeklyScheduleResponse();
        resp.setId(schedule.getId());
        resp.setServiceNumber(schedule.getServiceNumber());
        resp.setAirline(schedule.getAirline());
        resp.setSource(schedule.getSource());
        resp.setDestination(schedule.getDestination());
        resp.setDepartureTime(schedule.getDepartureTime());
        resp.setArrivalTime(schedule.getArrivalTime());
        resp.setDuration(schedule.getDuration());
        resp.setAircraftId(schedule.getAircraftId());
        resp.setAircraftModel(schedule.getAircraftModel());
        resp.setRegistrationNumber(schedule.getRegistrationNumber());
        resp.setBaseFare(schedule.getBaseFare());
        resp.setTotalSeats(schedule.getTotalSeats());
        resp.setOperatingDays(schedule.getOperatingDays());
        resp.setStartDate(schedule.getStartDate());
        resp.setEndDate(schedule.getEndDate());
        resp.setStatus(schedule.getStatus());
        resp.setExcludedDates(schedule.getExcludedDates());
        resp.setCreatedAt(schedule.getCreatedAt());
        resp.setUpdatedAt(schedule.getUpdatedAt());

        try {
            int count = flightRepository.findByScheduleId(schedule.getId()).size();
            resp.setGeneratedFlightsCount(count);
        } catch (Exception e) {
            resp.setGeneratedFlightsCount(0);
        }

        return resp;
    }
}
