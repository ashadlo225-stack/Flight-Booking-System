package com.flight.flight.service;

import com.flight.flight.client.FareServiceClient;
import com.flight.flight.dto.FlightRequest;
import com.flight.flight.dto.FlightResponse;
import com.flight.flight.dto.FlightSeatsUpdateRequest;
import com.flight.flight.dto.FlightStatusUpdateRequest;
import com.flight.flight.dto.SeatLayoutSection;
import com.flight.flight.entity.Flight;
import com.flight.flight.util.SeatLayoutValidator;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flight.flight.exception.DuplicateFlightException;
import com.flight.flight.exception.InvalidFlightException;
import com.flight.flight.exception.ResourceNotFoundException;
import com.flight.flight.messaging.FlightCreatedEvent;
import com.flight.flight.messaging.FlightDeletedEvent;
import com.flight.flight.messaging.FlightEventPublisher;
import com.flight.flight.messaging.FlightRescheduledEvent;
import com.flight.flight.messaging.FlightUpdatedEvent;
import com.flight.flight.repository.FlightRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional
public class FlightServiceImpl implements FlightService {

    private static final Logger logger = LoggerFactory.getLogger(FlightServiceImpl.class);

    @Autowired
    private FlightRepository flightRepository;

    @Autowired
    private FlightEventPublisher flightEventPublisher;

    @Autowired
    private FareServiceClient fareServiceClient;

    @Autowired
    private ObjectMapper objectMapper;

    @Override
    public FlightResponse createFlight(FlightRequest request) {
        logger.info("Creating flight: {}", request.getFlightNumber());

        validateFlightRequest(request);

        if (flightRepository.existsByFlightNumber(request.getFlightNumber())) {
            throw new DuplicateFlightException("Flight with number '" + request.getFlightNumber() + "' already exists");
        }

        Flight flight = new Flight();
        flight.setFlightNumber(request.getFlightNumber().trim().toUpperCase());
        flight.setAirline(request.getAirline());
        flight.setSource(request.getSource().trim().toUpperCase());
        flight.setDestination(request.getDestination().trim().toUpperCase());
        flight.setDepartureDate(request.getDepartureDate());
        flight.setDepartureTime(request.getDepartureTime());
        flight.setArrivalDate(request.getArrivalDate() != null ? request.getArrivalDate() : request.getDepartureDate());
        flight.setArrivalTime(request.getArrivalTime());
        flight.setDuration(request.getDuration() != null ? request.getDuration() : calculateDuration(request.getDepartureTime(), request.getArrivalTime()));
        applySeatLayout(flight, request);
        flight.setTotalSeats(request.getTotalSeats());
        flight.setAvailableSeats(request.getAvailableSeats() != null ? request.getAvailableSeats() : request.getTotalSeats());
        flight.setStatus(request.getStatus() != null ? request.getStatus().toUpperCase() : "SCHEDULED");
        flight.setAircraftId(request.getAircraftId());
        flight.setAircraftModel(request.getAircraftModel());
        flight.setRegistrationNumber(request.getRegistrationNumber());
        flight.setScheduleId(request.getScheduleId());

        Flight savedFlight = flightRepository.save(flight);

        try {
            flightEventPublisher.publishFlightCreated(new FlightCreatedEvent(
                    savedFlight.getId(),
                    savedFlight.getFlightNumber(),
                    savedFlight.getAirline(),
                    savedFlight.getSource(),
                    savedFlight.getDestination(),
                    savedFlight.getDepartureDate(),
                    savedFlight.getDepartureTime(),
                    savedFlight.getArrivalTime(),
                    savedFlight.getTotalSeats(),
                    savedFlight.getAvailableSeats(),
                    savedFlight.getStatus()
            ));
        } catch (Exception e) {
            logger.warn("Failed to publish FlightCreatedEvent: {}", e.getMessage());
        }

        // The price of a flight lives in fare-service, so publish it as part of the create.
        if (!fareServiceClient.syncEconomyFare(savedFlight.getId(), request.getBasePrice())) {
            logger.warn("Flight {} was created without a fare in fare-service. " +
                    "It will be reported as 'Fare unavailable' until a base price is supplied.",
                    savedFlight.getFlightNumber());
        }

        return mapToFlightResponse(savedFlight);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FlightResponse> getAllFlights() {
        // Newest records first so newly generated schedules and cancellations are immediately
        // visible; id is the deterministic tie-breaker.
        return flightRepository.findAll(org.springframework.data.domain.Sort
                        .by(org.springframework.data.domain.Sort.Order.desc("createdAt"),
                            org.springframework.data.domain.Sort.Order.desc("id")))
                .stream()
                .map(this::mapToFlightResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public FlightResponse getFlightById(Long id) {
        Flight flight = flightRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Flight not found with id: " + id));
        return mapToFlightResponse(flight);
    }

    @Override
    @Transactional(readOnly = true)
    public FlightResponse getFlightByFlightNumber(String flightNumber) {
        Flight flight = flightRepository.findByFlightNumber(flightNumber.toUpperCase())
                .orElseThrow(() -> new ResourceNotFoundException("Flight not found with flight number: " + flightNumber));
        return mapToFlightResponse(flight);
    }

    @Override
    public FlightResponse updateFlight(Long id, FlightRequest request) {
        logger.info("Updating flight with id: {}", id);

        Flight flight = flightRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Flight not found with id: " + id));

        validateFlightRequest(request);

        if (!flight.getFlightNumber().equalsIgnoreCase(request.getFlightNumber()) &&
                flightRepository.existsByFlightNumber(request.getFlightNumber())) {
            throw new DuplicateFlightException("Flight with number '" + request.getFlightNumber() + "' already exists");
        }

        LocalDate oldDepartureDate = flight.getDepartureDate();
        LocalTime oldDepartureTime = flight.getDepartureTime();

        flight.setFlightNumber(request.getFlightNumber().trim().toUpperCase());
        flight.setAirline(request.getAirline());
        flight.setSource(request.getSource().trim().toUpperCase());
        flight.setDestination(request.getDestination().trim().toUpperCase());
        flight.setDepartureDate(request.getDepartureDate());
        flight.setDepartureTime(request.getDepartureTime());
        flight.setArrivalDate(request.getArrivalDate() != null ? request.getArrivalDate() : request.getDepartureDate());
        flight.setArrivalTime(request.getArrivalTime());
        if (request.getDuration() != null) {
            flight.setDuration(request.getDuration());
        }
        applySeatLayout(flight, request);
        flight.setTotalSeats(request.getTotalSeats());
        flight.setAvailableSeats(request.getAvailableSeats() != null ? request.getAvailableSeats() : flight.getAvailableSeats());
        if (request.getStatus() != null) {
            flight.setStatus(request.getStatus().toUpperCase());
        }
        if (request.getAircraftId() != null) {
            flight.setAircraftId(request.getAircraftId());
        }
        if (request.getAircraftModel() != null) {
            flight.setAircraftModel(request.getAircraftModel());
        }
        if (request.getRegistrationNumber() != null) {
            flight.setRegistrationNumber(request.getRegistrationNumber());
        }
        if (request.getScheduleId() != null) {
            flight.setScheduleId(request.getScheduleId());
        }

        Flight updatedFlight = flightRepository.save(flight);

        // Only touch the fare when the administrator actually sent a price.
        if (request.getBasePrice() != null
                && !fareServiceClient.syncEconomyFare(updatedFlight.getId(), request.getBasePrice())) {
            logger.warn("The base price of flight {} could not be published to fare-service.",
                    updatedFlight.getFlightNumber());
        }

        boolean scheduleChanged = (oldDepartureDate != null && !oldDepartureDate.equals(updatedFlight.getDepartureDate())) ||
                (oldDepartureTime != null && !oldDepartureTime.equals(updatedFlight.getDepartureTime()));

        if (scheduleChanged) {
            logger.info("Schedule change detected for flight {}. Publishing FlightRescheduledEvent...", updatedFlight.getFlightNumber());
            try {
                flightEventPublisher.publishFlightRescheduled(new FlightRescheduledEvent(
                        updatedFlight.getId(),
                        updatedFlight.getFlightNumber(),
                        oldDepartureDate,
                        oldDepartureTime,
                        updatedFlight.getDepartureDate(),
                        updatedFlight.getDepartureTime()
                ));
            } catch (Exception e) {
                logger.warn("Failed to publish FlightRescheduledEvent: {}", e.getMessage());
            }
        }

        try {
            flightEventPublisher.publishFlightUpdated(new FlightUpdatedEvent(
                    updatedFlight.getId(),
                    updatedFlight.getFlightNumber(),
                    updatedFlight.getAirline(),
                    updatedFlight.getSource(),
                    updatedFlight.getDestination(),
                    updatedFlight.getDepartureDate(),
                    updatedFlight.getDepartureTime(),
                    updatedFlight.getArrivalTime(),
                    updatedFlight.getTotalSeats(),
                    updatedFlight.getAvailableSeats(),
                    updatedFlight.getStatus()
            ));
        } catch (Exception e) {
            logger.warn("Failed to publish FlightUpdatedEvent: {}", e.getMessage());
        }

        return mapToFlightResponse(updatedFlight);
    }

    @Override
    public void deleteFlight(Long id) {
        logger.info("Deleting flight with id: {}", id);
        Flight flight = flightRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Flight not found with id: " + id));

        flightRepository.delete(flight);

        try {
            flightEventPublisher.publishFlightDeleted(new FlightDeletedEvent(id, flight.getFlightNumber()));
        } catch (Exception e) {
            logger.warn("Failed to publish FlightDeletedEvent: {}", e.getMessage());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<FlightResponse> getFlightsBySource(String source) {
        return flightRepository.findBySourceIgnoreCase(source).stream()
                .map(this::mapToFlightResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<FlightResponse> getFlightsByDestination(String destination) {
        return flightRepository.findByDestinationIgnoreCase(destination).stream()
                .map(this::mapToFlightResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<FlightResponse> searchFlights(String source, String destination, LocalDate departureDate) {
        List<Flight> candidates;
        if (source != null && destination != null && departureDate != null) {
            candidates = flightRepository.findBySourceIgnoreCaseAndDestinationIgnoreCaseAndDepartureDate(
                    source.trim(), destination.trim(), departureDate);
        } else if (source != null && destination != null) {
            candidates = flightRepository.findBySourceIgnoreCaseAndDestinationIgnoreCase(
                    source.trim(), destination.trim());
        } else if (source != null) {
            candidates = flightRepository.findBySourceIgnoreCase(source.trim());
        } else if (destination != null) {
            candidates = flightRepository.findByDestinationIgnoreCase(destination.trim());
        } else {
            candidates = flightRepository.findAll();
        }

        // The catalogue stores city names (DELHI, MUMBAI) while the UI also uses
        // airport codes (DEL, BOM). Fall back to a full scan so both spellings
        // resolve to the same flights instead of silently returning no results.
        if (candidates.isEmpty() && (source != null || destination != null)) {
            candidates = flightRepository.findAll();
        }

        LocalDate searchDate = departureDate;
        LocalDateTime now = LocalDateTime.now();
        Map<String, Flight> unique = new LinkedHashMap<>();

        for (Flight flight : candidates) {
            if (flight == null || flight.getDepartureDate() == null || flight.getDepartureTime() == null) {
                continue;
            }
            if ("CANCELLED".equalsIgnoreCase(flight.getStatus())
                    || "COMPLETED".equalsIgnoreCase(flight.getStatus())) {
                continue;
            }
            if (source != null && !matchesLocation(flight.getSource(), source)) {
                continue;
            }
            if (destination != null && !matchesLocation(flight.getDestination(), destination)) {
                continue;
            }
            if (searchDate != null && !searchDate.equals(flight.getDepartureDate())) {
                continue;
            }
            if (searchDate == null && flight.getDepartureDate().isBefore(now.toLocalDate())) {
                continue;
            }
            if (flight.getAvailableSeats() == null || flight.getAvailableSeats() <= 0) {
                continue;
            }
            LocalDateTime departure = LocalDateTime.of(flight.getDepartureDate(), flight.getDepartureTime());
            if (departure.isBefore(now.plusHours(8))) {
                continue;
            }

            // A scheduled flight instance is uniquely identified by its operating date,
            // departure time and flight number. Repeating rows in a join must never create
            // a second search card.
            String identity = flight.getFlightNumber() + "|" + flight.getDepartureDate()
                    + "|" + flight.getDepartureTime() + "|" + flight.getId();
            unique.putIfAbsent(identity, flight);
        }

        return unique.values().stream()
                .sorted(Comparator.comparing(Flight::getDepartureDate)
                        .thenComparing(Flight::getDepartureTime)
                        .thenComparing(Flight::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(this::mapToFlightResponse)
                .collect(Collectors.toList());
    }

    @Override
    public FlightResponse updateFlightStatus(Long id, FlightStatusUpdateRequest request) {
        Flight flight = flightRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Flight not found with id: " + id));

        String newStatus = request.getStatus().toUpperCase();
        flight.setStatus(newStatus);
        if ("CANCELLED".equals(newStatus)) {
            if (flight.getCancelledAt() == null) {
                flight.setCancelledAt(java.time.LocalDateTime.now());
            }
            if (request.getCancellationReason() != null && !request.getCancellationReason().isBlank()) {
                flight.setCancellationReason(request.getCancellationReason().trim());
            }
        } else {
            // Reactivating a flight clears the cancellation audit fields.
            flight.setCancelledAt(null);
            flight.setCancellationReason(null);
        }
        Flight updatedFlight = flightRepository.save(flight);

        try {
            flightEventPublisher.publishFlightUpdated(new FlightUpdatedEvent(
                    updatedFlight.getId(),
                    updatedFlight.getFlightNumber(),
                    updatedFlight.getAirline(),
                    updatedFlight.getSource(),
                    updatedFlight.getDestination(),
                    updatedFlight.getDepartureDate(),
                    updatedFlight.getDepartureTime(),
                    updatedFlight.getArrivalTime(),
                    updatedFlight.getTotalSeats(),
                    updatedFlight.getAvailableSeats(),
                    updatedFlight.getStatus()
            ));
        } catch (Exception e) {
            logger.warn("Failed to publish FlightUpdatedEvent: {}", e.getMessage());
        }

        return mapToFlightResponse(updatedFlight);
    }

    @Override
    public FlightResponse updateAvailableSeats(Long id, FlightSeatsUpdateRequest request) {
        Flight flight = flightRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Flight not found with id: " + id));

        if (request.getAvailableSeats() < 0 || request.getAvailableSeats() > flight.getTotalSeats()) {
            throw new InvalidFlightException("Available seats must be between 0 and total seats (" + flight.getTotalSeats() + ")");
        }

        flight.setAvailableSeats(request.getAvailableSeats());
        Flight updatedFlight = flightRepository.save(flight);

        try {
            flightEventPublisher.publishFlightUpdated(new FlightUpdatedEvent(
                    updatedFlight.getId(),
                    updatedFlight.getFlightNumber(),
                    updatedFlight.getAirline(),
                    updatedFlight.getSource(),
                    updatedFlight.getDestination(),
                    updatedFlight.getDepartureDate(),
                    updatedFlight.getDepartureTime(),
                    updatedFlight.getArrivalTime(),
                    updatedFlight.getTotalSeats(),
                    updatedFlight.getAvailableSeats(),
                    updatedFlight.getStatus()
            ));
        } catch (Exception e) {
            logger.warn("Failed to publish FlightUpdatedEvent: {}", e.getMessage());
        }

        return mapToFlightResponse(updatedFlight);
    }

    private static final Map<String, List<String>> CITY_ALIASES = Map.ofEntries(
            Map.entry("DEL", List.of("DEL", "DELHI", "NEW DELHI")),
            Map.entry("BOM", List.of("BOM", "MUMBAI", "BOMBAY")),
            Map.entry("BLR", List.of("BLR", "BANGALORE", "BENGALURU")),
            Map.entry("MAA", List.of("MAA", "CHENNAI", "MADRAS")),
            Map.entry("HYD", List.of("HYD", "HYDERABAD")),
            Map.entry("CCU", List.of("CCU", "KOLKATA", "CALCUTTA")),
            Map.entry("COK", List.of("COK", "KOCHI", "COCHIN")),
            Map.entry("GOI", List.of("GOI", "GOA")),
            Map.entry("PNQ", List.of("PNQ", "PUNE"))
    );

    /** Matches a stored city name against a city name or airport code. */
    private boolean matchesLocation(String flightLocation, String query) {
        if (flightLocation == null || query == null || query.isBlank()) {
            return true;
        }
        String location = flightLocation.trim().toUpperCase();
        String value = query.trim().toUpperCase();
        if (location.equals(value) || location.contains(value) || value.contains(location)) {
            return true;
        }
        for (List<String> aliases : CITY_ALIASES.values()) {
            if (aliases.contains(location) && aliases.contains(value)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Applies an optional per-flight seat layout override. When row sections are
     * supplied the capacity becomes authoritative and is checked against the
     * requested total seat count.
     */
    private void applySeatLayout(Flight flight, FlightRequest request) {
        boolean hasSections = request.getLayoutSections() != null && !request.getLayoutSections().isEmpty();
        boolean hasLayout = request.getSeatLayout() != null && !request.getSeatLayout().isBlank();
        if (!hasSections && !hasLayout) {
            return;
        }

        String layout = SeatLayoutValidator.resolveLayout(
                request.getSeatLayout(), request.getLayoutSections(), request.getTotalSeats());
        flight.setSeatLayout(layout);
        if (SeatLayoutValidator.COMBINED.equals(layout)) {
            int capacity = SeatLayoutValidator.capacityOf(request.getLayoutSections());
            request.setTotalSeats(capacity);
            try {
                flight.setLayoutConfiguration(objectMapper.writeValueAsString(request.getLayoutSections()));
            } catch (Exception e) {
                throw new InvalidFlightException("The seat layout could not be saved: " + e.getMessage());
            }
        } else {
            flight.setLayoutConfiguration(null);
        }
    }

    private List<SeatLayoutSection> readSections(String json) {
        if (json == null || json.isBlank()) {
            return new java.util.ArrayList<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<SeatLayoutSection>>() { });
        } catch (Exception e) {
            logger.warn("Stored flight seat layout could not be read: {}", e.getMessage());
            return new java.util.ArrayList<>();
        }
    }

    private void validateFlightRequest(FlightRequest request) {
        if (request.getSource().trim().equalsIgnoreCase(request.getDestination().trim())) {
            throw new InvalidFlightException("Flight source and destination cannot be the same");
        }
        if (request.getTotalSeats() <= 0) {
            throw new InvalidFlightException("Total seats must be greater than zero");
        }
        if (request.getAvailableSeats() != null && request.getAvailableSeats() > request.getTotalSeats()) {
            throw new InvalidFlightException("Available seats cannot exceed total seats");
        }
    }

    private String calculateDuration(java.time.LocalTime departure, java.time.LocalTime arrival) {
        if (departure == null || arrival == null) {
            return "02:00";
        }
        long minutes = java.time.Duration.between(departure, arrival).toMinutes();
        if (minutes < 0) {
            minutes += 24 * 60; // next day arrival
        }
        long hours = minutes / 60;
        long mins = minutes % 60;
        return String.format("%02d:%02d", hours, mins);
    }

    private FlightResponse mapToFlightResponse(Flight flight) {
        FlightResponse resp = new FlightResponse(
                flight.getId(),
                flight.getFlightNumber(),
                flight.getAirline(),
                flight.getSource(),
                flight.getDestination(),
                flight.getDepartureDate(),
                flight.getDepartureTime(),
                flight.getArrivalDate() != null ? flight.getArrivalDate() : flight.getDepartureDate(),
                flight.getArrivalTime(),
                flight.getDuration() != null ? flight.getDuration() : calculateDuration(flight.getDepartureTime(), flight.getArrivalTime()),
                flight.getTotalSeats(),
                flight.getAvailableSeats(),
                flight.getStatus(),
                flight.getCreatedAt(),
                flight.getUpdatedAt()
        );
        resp.setCancellationReason(flight.getCancellationReason());
        resp.setCancelledAt(flight.getCancelledAt());
        resp.setAircraftId(flight.getAircraftId());
        resp.setAircraftModel(flight.getAircraftModel());
        resp.setRegistrationNumber(flight.getRegistrationNumber());
        resp.setScheduleId(flight.getScheduleId());
        resp.setOperatingDays(flight.getOperatingDays() != null && !flight.getOperatingDays().isBlank() 
                ? flight.getOperatingDays() 
                : "MONDAY,TUESDAY,WEDNESDAY,THURSDAY,FRIDAY,SATURDAY,SUNDAY");
        resp.setSeatLayout(flight.getSeatLayout());
        resp.setLayoutSections(readSections(flight.getLayoutConfiguration()));

        if (flight.getDepartureDate() != null && flight.getDepartureTime() != null) {
            java.time.LocalDateTime departureDateTime = flight.getDepartureDate().atTime(flight.getDepartureTime());
            java.time.LocalDateTime now = java.time.LocalDateTime.now();
            double hours = java.time.Duration.between(now, departureDateTime).toMinutes() / 60.0;
            resp.setCutoffHoursRemaining(Math.round(hours * 10.0) / 10.0);
            boolean isBookable = hours >= 8.0 
                    && !"CANCELLED".equalsIgnoreCase(flight.getStatus()) 
                    && (flight.getAvailableSeats() != null && flight.getAvailableSeats() > 0);
            resp.setBookable(isBookable);
        } else {
            resp.setBookable(true);
            resp.setCutoffHoursRemaining(999.0);
        }

        return resp;
    }
}
