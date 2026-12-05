package com.flight.tracking.service;

import com.flight.tracking.dto.*;
import com.flight.tracking.entity.FlightStatus;
import com.flight.tracking.entity.FlightTracking;
import com.flight.tracking.entity.FlightTrackingHistory;
import com.flight.tracking.exception.InvalidOperationException;
import com.flight.tracking.exception.ResourceNotFoundException;
import com.flight.tracking.exception.UnauthorizedException;
import com.flight.tracking.messaging.*;
import com.flight.tracking.provider.FlightTrackingProvider;
import com.flight.tracking.repository.FlightTrackingHistoryRepository;
import com.flight.tracking.repository.FlightTrackingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
public class FlightTrackingServiceImpl implements FlightTrackingService {

    private static final Logger logger = LoggerFactory.getLogger(FlightTrackingServiceImpl.class);

    @Autowired
    private FlightTrackingRepository trackingRepository;

    @Autowired
    private FlightTrackingHistoryRepository historyRepository;

    @Autowired
    @Qualifier("mockFlightTrackingProvider")
    private FlightTrackingProvider trackingProvider;

    @Autowired
    private TrackingEventPublisher eventPublisher;

    private boolean isAuthorizedToModify(String role) {
        if (role == null) return false;
        String r = role.toUpperCase();
        return r.contains("ADMIN") || r.contains("SUPPORT") || r.contains("AIRPORT") || r.contains("AIRCRAFT");
    }

    private void verifyStaffRole(String role) {
        if (!isAuthorizedToModify(role)) {
            throw new UnauthorizedException("Access denied: You do not have permission to modify flight tracking operational data");
        }
    }

    @Override
    public FlightTrackingResponse createTracking(FlightTrackingRequest request, String requestingRole) {
        verifyStaffRole(requestingRole);

        FlightTracking tracking = trackingRepository.findByFlightNumber(request.getFlightNumber())
                .orElse(new FlightTracking());

        tracking.setFlightId(request.getFlightId());
        tracking.setFlightNumber(request.getFlightNumber());
        tracking.setAirline(request.getAirline());
        tracking.setOrigin(request.getOrigin());
        tracking.setDestination(request.getDestination());
        tracking.setStatus(request.getStatus() != null ? request.getStatus() : FlightStatus.SCHEDULED);
        tracking.setGate(request.getGate());
        tracking.setTerminal(request.getTerminal());
        tracking.setScheduledDepartureTime(request.getScheduledDepartureTime());
        tracking.setScheduledArrivalTime(request.getScheduledArrivalTime());
        tracking.setLatitude(request.getLatitude());
        tracking.setLongitude(request.getLongitude());
        tracking.setAltitude(request.getAltitude());
        tracking.setSpeed(request.getSpeed());
        tracking.setHeading(request.getHeading());
        tracking.setLastUpdated(LocalDateTime.now());

        FlightTracking saved = trackingRepository.save(tracking);

        if (saved.getLatitude() != null && saved.getLongitude() != null) {
            historyRepository.save(new FlightTrackingHistory(
                    saved.getFlightId(), saved.getFlightNumber(), saved.getLatitude(), saved.getLongitude(),
                    saved.getAltitude(), saved.getSpeed(), saved.getHeading(), saved.getStatus(), LocalDateTime.now()
            ));
        }

        return mapToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public FlightTrackingResponse getTrackingById(Long id) {
        FlightTracking tracking = trackingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Flight tracking record not found for ID: " + id));
        return mapToResponse(tracking);
    }

    @Override
    @Transactional(readOnly = true)
    public FlightTrackingResponse getTrackingByFlightId(Long flightId) {
        FlightTracking tracking = trackingRepository.findByFlightId(flightId)
                .orElseThrow(() -> new ResourceNotFoundException("Flight tracking record not found for flight ID: " + flightId));
        return mapToResponse(tracking);
    }

    @Override
    @Transactional(readOnly = true)
    public FlightTrackingResponse getTrackingByFlightNumber(String flightNumber) {
        FlightTracking tracking = trackingRepository.findByFlightNumber(flightNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Flight tracking record not found for flight number: " + flightNumber));
        return mapToResponse(tracking);
    }

    @Override
    @Transactional(readOnly = true)
    public FlightTrackingResponse getLatestLocation(String flightNumber) {
        FlightTracking tracking = trackingRepository.findByFlightNumber(flightNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Flight tracking record not found for flight number: " + flightNumber));
        return mapToResponse(tracking);
    }

    @Override
    @Transactional(readOnly = true)
    public FlightHistoryResponse getTrackingHistory(Long flightId) {
        FlightTracking tracking = trackingRepository.findByFlightId(flightId)
                .orElseThrow(() -> new ResourceNotFoundException("Flight tracking record not found for flight ID: " + flightId));

        List<FlightTrackingHistory> historyList = historyRepository.findByFlightIdOrderByRecordedAtAsc(flightId);
        List<HistoryPointDTO> points = historyList.stream()
                .map(h -> new HistoryPointDTO(h.getLatitude(), h.getLongitude(), h.getAltitude(), h.getSpeed(), h.getHeading(), h.getStatus(), h.getRecordedAt()))
                .collect(Collectors.toList());

        return new FlightHistoryResponse(tracking.getFlightId(), tracking.getFlightNumber(), points);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FlightTrackingResponse> getTrackingByStatus(FlightStatus status) {
        return trackingRepository.findByStatus(status).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<FlightTrackingResponse> getActiveFlights() {
        List<FlightStatus> activeStatuses = Arrays.asList(FlightStatus.BOARDING, FlightStatus.GATE_CLOSED, FlightStatus.DEPARTED, FlightStatus.IN_AIR, FlightStatus.DELAYED);
        return trackingRepository.findByStatusIn(activeStatuses).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    public FlightTrackingResponse updateStatus(Long trackingId, StatusUpdateDTO dto, String requestingRole) {
        verifyStaffRole(requestingRole);

        FlightTracking tracking = trackingRepository.findById(trackingId)
                .orElseThrow(() -> new ResourceNotFoundException("Flight tracking record not found for ID: " + trackingId));

        FlightStatus oldStatus = tracking.getStatus();
        tracking.setStatus(dto.getStatus());
        tracking.setLastUpdated(LocalDateTime.now());

        if (dto.getStatus() == FlightStatus.DEPARTED && tracking.getActualDepartureTime() == null) {
            tracking.setActualDepartureTime(LocalDateTime.now());
        } else if (dto.getStatus() == FlightStatus.LANDED || dto.getStatus() == FlightStatus.ARRIVED) {
            if (tracking.getActualArrivalTime() == null) {
                tracking.setActualArrivalTime(LocalDateTime.now());
            }
        }

        FlightTracking saved = trackingRepository.save(tracking);

        // Publish events for meaningful status changes
        String eventId = UUID.randomUUID().toString();
        if (dto.getStatus() == FlightStatus.DEPARTED) {
            eventPublisher.publishFlightDeparted(new FlightDepartedEvent(
                    eventId, saved.getFlightId(), saved.getFlightNumber(), saved.getAirline(),
                    saved.getOrigin(), saved.getDestination(), saved.getGate(), saved.getActualDepartureTime(), LocalDateTime.now()
            ));
        } else if (dto.getStatus() == FlightStatus.LANDED || dto.getStatus() == FlightStatus.ARRIVED) {
            eventPublisher.publishFlightLanded(new FlightLandedEvent(
                    eventId, saved.getFlightId(), saved.getFlightNumber(), saved.getAirline(),
                    saved.getOrigin(), saved.getDestination(), saved.getGate(), saved.getActualArrivalTime(), LocalDateTime.now()
            ));
        } else if (dto.getStatus() == FlightStatus.CANCELLED) {
            eventPublisher.publishFlightCancelled(new FlightCancelledEvent(
                    eventId, saved.getFlightId(), saved.getFlightNumber(), saved.getAirline(),
                    saved.getOrigin(), saved.getDestination(), dto.getReason(), LocalDateTime.now()
            ));
        }

        return mapToResponse(saved);
    }

    @Override
    public FlightTrackingResponse updateLocation(Long trackingId, LocationUpdateDTO dto, String requestingRole) {
        verifyStaffRole(requestingRole);

        FlightTracking tracking = trackingRepository.findById(trackingId)
                .orElseThrow(() -> new ResourceNotFoundException("Flight tracking record not found for ID: " + trackingId));

        tracking.setLatitude(dto.getLatitude());
        tracking.setLongitude(dto.getLongitude());
        if (dto.getAltitude() != null) tracking.setAltitude(dto.getAltitude());
        if (dto.getSpeed() != null) tracking.setSpeed(dto.getSpeed());
        if (dto.getHeading() != null) tracking.setHeading(dto.getHeading());
        tracking.setLastUpdated(dto.getTimestamp() != null ? dto.getTimestamp() : LocalDateTime.now());

        FlightTracking saved = trackingRepository.save(tracking);

        // Record history point
        historyRepository.save(new FlightTrackingHistory(
                saved.getFlightId(), saved.getFlightNumber(), saved.getLatitude(), saved.getLongitude(),
                saved.getAltitude(), saved.getSpeed(), saved.getHeading(), saved.getStatus(), saved.getLastUpdated()
        ));

        // Publish live location event
        eventPublisher.publishLocationUpdated(new FlightLocationUpdatedEvent(
                UUID.randomUUID().toString(), saved.getFlightId(), saved.getFlightNumber(),
                saved.getLatitude(), saved.getLongitude(), saved.getAltitude(), saved.getSpeed(), saved.getHeading(), saved.getLastUpdated()
        ));

        return mapToResponse(saved);
    }

    @Override
    public FlightTrackingResponse addDelay(Long trackingId, DelayUpdateDTO dto, String requestingRole) {
        verifyStaffRole(requestingRole);

        FlightTracking tracking = trackingRepository.findById(trackingId)
                .orElseThrow(() -> new ResourceNotFoundException("Flight tracking record not found for ID: " + trackingId));

        tracking.setDelayMinutes(dto.getDelayMinutes());
        tracking.setDelayReason(dto.getReason());
        tracking.setStatus(FlightStatus.DELAYED);
        tracking.setLastUpdated(LocalDateTime.now());

        LocalDateTime newDep = tracking.getScheduledDepartureTime() != null ?
                tracking.getScheduledDepartureTime().plusMinutes(dto.getDelayMinutes()) : LocalDateTime.now().plusMinutes(dto.getDelayMinutes());

        FlightTracking saved = trackingRepository.save(tracking);

        // Publish FlightDelayedEvent for affected passengers
        eventPublisher.publishFlightDelayed(new FlightDelayedEvent(
                UUID.randomUUID().toString(), saved.getFlightId(), saved.getFlightNumber(), saved.getAirline(),
                saved.getOrigin(), saved.getDestination(), dto.getDelayMinutes(), dto.getReason(), newDep, LocalDateTime.now()
        ));

        return mapToResponse(saved);
    }

    @Override
    public FlightTrackingResponse updateGate(Long trackingId, GateUpdateDTO dto, String requestingRole) {
        verifyStaffRole(requestingRole);

        FlightTracking tracking = trackingRepository.findById(trackingId)
                .orElseThrow(() -> new ResourceNotFoundException("Flight tracking record not found for ID: " + trackingId));

        String oldGate = tracking.getGate();
        tracking.setGate(dto.getGate());
        if (dto.getTerminal() != null) tracking.setTerminal(dto.getTerminal());
        tracking.setLastUpdated(LocalDateTime.now());

        FlightTracking saved = trackingRepository.save(tracking);

        // Publish FlightGateChangedEvent for affected passengers
        eventPublisher.publishGateChanged(new FlightGateChangedEvent(
                UUID.randomUUID().toString(), saved.getFlightId(), saved.getFlightNumber(), saved.getAirline(),
                saved.getOrigin(), saved.getDestination(), oldGate, dto.getGate(), saved.getTerminal(), LocalDateTime.now()
        ));

        return mapToResponse(saved);
    }

    @Override
    public FlightTrackingResponse markDeparted(Long trackingId, String requestingRole) {
        verifyStaffRole(requestingRole);

        FlightTracking tracking = trackingRepository.findById(trackingId)
                .orElseThrow(() -> new ResourceNotFoundException("Flight tracking record not found for ID: " + trackingId));

        tracking.setStatus(FlightStatus.DEPARTED);
        tracking.setActualDepartureTime(LocalDateTime.now());
        tracking.setLastUpdated(LocalDateTime.now());

        FlightTracking saved = trackingRepository.save(tracking);

        eventPublisher.publishFlightDeparted(new FlightDepartedEvent(
                UUID.randomUUID().toString(), saved.getFlightId(), saved.getFlightNumber(), saved.getAirline(),
                saved.getOrigin(), saved.getDestination(), saved.getGate(), saved.getActualDepartureTime(), LocalDateTime.now()
        ));

        return mapToResponse(saved);
    }

    @Override
    public FlightTrackingResponse markLanded(Long trackingId, String requestingRole) {
        verifyStaffRole(requestingRole);

        FlightTracking tracking = trackingRepository.findById(trackingId)
                .orElseThrow(() -> new ResourceNotFoundException("Flight tracking record not found for ID: " + trackingId));

        tracking.setStatus(FlightStatus.LANDED);
        tracking.setActualArrivalTime(LocalDateTime.now());
        tracking.setLastUpdated(LocalDateTime.now());

        FlightTracking saved = trackingRepository.save(tracking);

        eventPublisher.publishFlightLanded(new FlightLandedEvent(
                UUID.randomUUID().toString(), saved.getFlightId(), saved.getFlightNumber(), saved.getAirline(),
                saved.getOrigin(), saved.getDestination(), saved.getGate(), saved.getActualArrivalTime(), LocalDateTime.now()
        ));

        return mapToResponse(saved);
    }

    @Override
    public FlightTrackingResponse cancelFlight(Long trackingId, String reason, String requestingRole) {
        verifyStaffRole(requestingRole);

        FlightTracking tracking = trackingRepository.findById(trackingId)
                .orElseThrow(() -> new ResourceNotFoundException("Flight tracking record not found for ID: " + trackingId));

        tracking.setStatus(FlightStatus.CANCELLED);
        tracking.setDelayReason(reason);
        tracking.setLastUpdated(LocalDateTime.now());

        FlightTracking saved = trackingRepository.save(tracking);

        eventPublisher.publishFlightCancelled(new FlightCancelledEvent(
                UUID.randomUUID().toString(), saved.getFlightId(), saved.getFlightNumber(), saved.getAirline(),
                saved.getOrigin(), saved.getDestination(), reason, LocalDateTime.now()
        ));

        return mapToResponse(saved);
    }

    @Override
    public void updateAllInAirFlightsLocation() {
        List<FlightTracking> inAirFlights = trackingRepository.findByStatus(FlightStatus.IN_AIR);
        if (inAirFlights.isEmpty()) {
            logger.debug("No active IN_AIR flights to update during 5-minute tracking cycle.");
            return;
        }

        logger.info("Executing 5-minute airborne tracking update for {} IN_AIR flights via provider: {}",
                inAirFlights.size(), trackingProvider.getProviderName());

        for (FlightTracking flight : inAirFlights) {
            try {
                LocationUpdateDTO liveLoc = trackingProvider.fetchLiveLocation(flight);
                flight.setLatitude(liveLoc.getLatitude());
                flight.setLongitude(liveLoc.getLongitude());
                flight.setAltitude(liveLoc.getAltitude());
                flight.setSpeed(liveLoc.getSpeed());
                flight.setHeading(liveLoc.getHeading());
                flight.setLastUpdated(LocalDateTime.now());

                trackingRepository.save(flight);

                historyRepository.save(new FlightTrackingHistory(
                        flight.getFlightId(), flight.getFlightNumber(), flight.getLatitude(), flight.getLongitude(),
                        flight.getAltitude(), flight.getSpeed(), flight.getHeading(), flight.getStatus(), flight.getLastUpdated()
                ));

                // Publish live location event to RabbitMQ (NO EMAIL SENT)
                eventPublisher.publishLocationUpdated(new FlightLocationUpdatedEvent(
                        UUID.randomUUID().toString(), flight.getFlightId(), flight.getFlightNumber(),
                        flight.getLatitude(), flight.getLongitude(), flight.getAltitude(), flight.getSpeed(),
                        flight.getHeading(), flight.getLastUpdated()
                ));
            } catch (Exception e) {
                logger.error("Failed to update tracking for flight {}: {}", flight.getFlightNumber(), e.getMessage());
            }
        }
    }

    private FlightTrackingResponse mapToResponse(FlightTracking t) {
        FlightTrackingResponse res = new FlightTrackingResponse();
        res.setId(t.getId());
        res.setFlightId(t.getFlightId());
        res.setFlightNumber(t.getFlightNumber());
        res.setAirline(t.getAirline());
        res.setOrigin(t.getOrigin());
        res.setDestination(t.getDestination());
        res.setStatus(t.getStatus());
        res.setGate(t.getGate());
        res.setTerminal(t.getTerminal());
        res.setDelayMinutes(t.getDelayMinutes());
        res.setDelayReason(t.getDelayReason());
        res.setScheduledDepartureTime(t.getScheduledDepartureTime());
        res.setActualDepartureTime(t.getActualDepartureTime());
        res.setScheduledArrivalTime(t.getScheduledArrivalTime());
        res.setActualArrivalTime(t.getActualArrivalTime());
        res.setAltitude(t.getAltitude());
        res.setSpeed(t.getSpeed());
        res.setHeading(t.getHeading());
        res.setLastUpdated(t.getLastUpdated());

        // Location & Stale Data Rule
        LocalDateTime now = LocalDateTime.now();
        if (t.getStatus() == FlightStatus.IN_AIR) {
            long minutesSinceUpdate = t.getLastUpdated() != null ? ChronoUnit.MINUTES.between(t.getLastUpdated(), now) : 999;
            if (minutesSinceUpdate > 15 || t.getLatitude() == null || t.getLongitude() == null) {
                res.setTrackingAvailable(false);
                res.setTrackingMessage("Latest aircraft location is temporarily unavailable");
                res.setLocation(null);
            } else {
                res.setTrackingAvailable(true);
                res.setTrackingMessage("Live airborne tracking active");
                res.setLocation(new LocationDTO(t.getLatitude(), t.getLongitude()));
            }
        } else if (t.getStatus() == FlightStatus.SCHEDULED || t.getStatus() == FlightStatus.BOARDING || t.getStatus() == FlightStatus.GATE_CLOSED) {
            res.setTrackingAvailable(false);
            res.setTrackingMessage("Aircraft is on the ground preparing for departure");
            res.setLocation(null);
        } else if (t.getStatus() == FlightStatus.DEPARTED) {
            if (t.getLatitude() != null && t.getLongitude() != null) {
                res.setTrackingAvailable(true);
                res.setTrackingMessage("Aircraft has departed and radar signal acquired");
                res.setLocation(new LocationDTO(t.getLatitude(), t.getLongitude()));
            } else {
                res.setTrackingAvailable(false);
                res.setTrackingMessage("Aircraft has departed, awaiting airborne radar coordinates");
                res.setLocation(null);
            }
        } else if (t.getStatus() == FlightStatus.LANDED || t.getStatus() == FlightStatus.ARRIVED) {
            res.setTrackingAvailable(false);
            res.setTrackingMessage("Aircraft has landed at " + t.getDestination() + " airport");
            res.setLocation(null);
        } else if (t.getStatus() == FlightStatus.CANCELLED) {
            res.setTrackingAvailable(false);
            res.setTrackingMessage("Flight is cancelled");
            res.setLocation(null);
        } else {
            res.setTrackingAvailable(t.getLatitude() != null && t.getLongitude() != null);
            res.setTrackingMessage("Flight status: " + t.getStatus());
            if (t.getLatitude() != null && t.getLongitude() != null) {
                res.setLocation(new LocationDTO(t.getLatitude(), t.getLongitude()));
            }
        }

        return res;
    }
}
