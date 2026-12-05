package com.flight.flight.service;

import com.flight.flight.dto.AircraftPageResponse;
import com.flight.flight.dto.AircraftRequest;
import com.flight.flight.dto.AircraftResponse;
import com.flight.flight.dto.SeatLayoutSection;
import com.flight.flight.entity.Aircraft;
import com.flight.flight.exception.InvalidFlightException;
import com.flight.flight.exception.ResourceNotFoundException;
import com.flight.flight.repository.AircraftRepository;
import com.flight.flight.util.SeatLayoutValidator;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional
public class AircraftServiceImpl implements AircraftService {

    private static final Logger logger = LoggerFactory.getLogger(AircraftServiceImpl.class);

    @Autowired
    private AircraftRepository aircraftRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Override
    public AircraftResponse createAircraft(AircraftRequest request) {
        logger.info("Registering aircraft with registration: {}", request.getRegistrationNumber());

        if (aircraftRepository.existsByRegistrationNumber(request.getRegistrationNumber())) {
            throw new InvalidFlightException("Aircraft with registration number '" + request.getRegistrationNumber() + "' already exists");
        }

        Aircraft aircraft = new Aircraft();
        aircraft.setModel(request.getModel().trim());
        aircraft.setRegistrationNumber(request.getRegistrationNumber().trim().toUpperCase());
        aircraft.setTotalCapacity(request.getTotalCapacity());
        applySeatLayout(aircraft, request);
        aircraft.setAirline(request.getAirline() != null ? request.getAirline() : "SkyWings Airlines");
        aircraft.setStatus(request.getStatus() != null ? request.getStatus().toUpperCase() : "ACTIVE");
        aircraft.setOperationalNotes(request.getOperationalNotes());

        Aircraft saved = aircraftRepository.save(aircraft);
        return mapToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AircraftResponse> getAllAircraft() {
        return aircraftRepository.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public AircraftPageResponse getAircraftPage(int page, int size, String search, String sort) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String term = search != null ? search.trim() : "";

        Sort ordered = resolveSort(sort);
        Pageable pageable = PageRequest.of(safePage - 1, safeSize, ordered);
        Page<Aircraft> result = aircraftRepository
                .findByModelContainingIgnoreCaseOrRegistrationNumberContainingIgnoreCaseOrAirlineContainingIgnoreCase(
                        term, term, term, pageable);

        // A filter can shrink the result set below the requested page; clamp to the last page
        // that actually exists instead of returning an empty table.
        if (result.getTotalPages() > 0 && safePage > result.getTotalPages()) {
            safePage = result.getTotalPages();
            result = aircraftRepository
                    .findByModelContainingIgnoreCaseOrRegistrationNumberContainingIgnoreCaseOrAirlineContainingIgnoreCase(
                            term, term, term, PageRequest.of(safePage - 1, safeSize, ordered));
        }

        List<AircraftResponse> content = result.getContent().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());

        return new AircraftPageResponse(content, safePage, safeSize, result.getTotalElements(),
                result.getTotalPages(), sort != null ? sort : "latest");
    }

    private static final java.util.Set<String> ALLOWED_SORTS = java.util.Set.of(
            "latest", "earliest", "model", "model-desc", "registration", "registration-desc",
            "capacity", "capacity-asc", "layout", "status");

    private Sort resolveSort(String sort) {
        String key = sort != null && !sort.isBlank() ? sort.trim().toLowerCase() : "latest";
        if (!ALLOWED_SORTS.contains(key)) {
            throw new InvalidFlightException(
                    "Unsupported aircraft sort field '" + sort + "'. Use one of " + ALLOWED_SORTS + ".");
        }
        switch (key) {
            case "earliest":
                return Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"));
            case "model":
                return Sort.by(Sort.Order.asc("model"), Sort.Order.asc("id"));
            case "model-desc":
                return Sort.by(Sort.Order.desc("model"), Sort.Order.asc("id"));
            case "registration":
                return Sort.by(Sort.Order.asc("registrationNumber"), Sort.Order.asc("id"));
            case "registration-desc":
                return Sort.by(Sort.Order.desc("registrationNumber"), Sort.Order.asc("id"));
            case "capacity":
                return Sort.by(Sort.Order.desc("totalCapacity"), Sort.Order.asc("id"));
            case "capacity-asc":
                return Sort.by(Sort.Order.asc("totalCapacity"), Sort.Order.asc("id"));
            case "layout":
                return Sort.by(Sort.Order.asc("seatLayout"), Sort.Order.asc("id"));
            case "status":
                return Sort.by(Sort.Order.asc("status"), Sort.Order.asc("id"));
            case "latest":
            default:
                return Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public AircraftResponse getAircraftById(Long id) {
        Aircraft aircraft = aircraftRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Aircraft not found with id: " + id));
        return mapToResponse(aircraft);
    }

    @Override
    public AircraftResponse updateAircraft(Long id, AircraftRequest request) {
        logger.info("Updating aircraft with id: {}", id);

        Aircraft aircraft = aircraftRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Aircraft not found with id: " + id));

        if (!aircraft.getRegistrationNumber().equalsIgnoreCase(request.getRegistrationNumber()) &&
                aircraftRepository.existsByRegistrationNumber(request.getRegistrationNumber())) {
            throw new InvalidFlightException("Aircraft with registration number '" + request.getRegistrationNumber() + "' already exists");
        }

        aircraft.setModel(request.getModel().trim());
        aircraft.setRegistrationNumber(request.getRegistrationNumber().trim().toUpperCase());
        aircraft.setTotalCapacity(request.getTotalCapacity());
        applySeatLayout(aircraft, request);
        if (request.getAirline() != null) aircraft.setAirline(request.getAirline());
        if (request.getStatus() != null) aircraft.setStatus(request.getStatus().toUpperCase());
        aircraft.setOperationalNotes(request.getOperationalNotes());

        Aircraft updated = aircraftRepository.save(aircraft);
        return mapToResponse(updated);
    }

    @Override
    public void deleteAircraft(Long id) {
        logger.info("Deleting aircraft id: {}", id);
        Aircraft aircraft = aircraftRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Aircraft not found with id: " + id));
        aircraftRepository.delete(aircraft);
    }

    @Override
    public AircraftResponse updateAircraftStatus(Long id, String status) {
        Aircraft aircraft = aircraftRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Aircraft not found with id: " + id));
        aircraft.setStatus(status.toUpperCase());
        return mapToResponse(aircraftRepository.save(aircraft));
    }

    private AircraftResponse mapToResponse(Aircraft aircraft) {
        AircraftResponse response = new AircraftResponse(
                aircraft.getId(),
                aircraft.getModel(),
                aircraft.getRegistrationNumber(),
                aircraft.getTotalCapacity(),
                aircraft.getSeatLayout(),
                aircraft.getAirline(),
                aircraft.getStatus(),
                aircraft.getOperationalNotes(),
                aircraft.getCreatedAt(),
                aircraft.getUpdatedAt()
        );
        response.setLayoutSections(readSections(aircraft.getLayoutConfiguration()));
        return response;
    }

    /**
     * Validates and stores a seat layout. A combined layout is stored as JSON so
     * the seat service can generate exactly the configured rows and cabins.
     */
    private void applySeatLayout(Aircraft aircraft, AircraftRequest request) {
        String layout = SeatLayoutValidator.resolveLayout(
                request.getSeatLayout(), request.getLayoutSections(), request.getTotalCapacity());
        aircraft.setSeatLayout(layout);
        if (SeatLayoutValidator.COMBINED.equals(layout)) {
            int capacity = SeatLayoutValidator.capacityOf(request.getLayoutSections());
            aircraft.setTotalCapacity(capacity);
            aircraft.setLayoutConfiguration(writeSections(request.getLayoutSections()));
        } else {
            aircraft.setLayoutConfiguration(null);
        }
    }

    private String writeSections(java.util.List<SeatLayoutSection> sections) {
        try {
            return objectMapper.writeValueAsString(sections);
        } catch (Exception e) {
            throw new InvalidFlightException("The seat layout could not be saved: " + e.getMessage());
        }
    }

    private java.util.List<SeatLayoutSection> readSections(String json) {
        if (json == null || json.isBlank()) {
            return new java.util.ArrayList<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<java.util.List<SeatLayoutSection>>() { });
        } catch (Exception e) {
            logger.warn("Stored seat layout could not be read: {}", e.getMessage());
            return new java.util.ArrayList<>();
        }
    }
}
