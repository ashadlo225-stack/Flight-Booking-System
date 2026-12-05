package com.flight.tracking.service;

import com.flight.tracking.dto.*;
import com.flight.tracking.entity.FlightStatus;

import java.util.List;

public interface FlightTrackingService {

    FlightTrackingResponse createTracking(FlightTrackingRequest request, String requestingRole);

    FlightTrackingResponse getTrackingById(Long id);

    FlightTrackingResponse getTrackingByFlightId(Long flightId);

    FlightTrackingResponse getTrackingByFlightNumber(String flightNumber);

    FlightTrackingResponse getLatestLocation(String flightNumber);

    FlightHistoryResponse getTrackingHistory(Long flightId);

    List<FlightTrackingResponse> getTrackingByStatus(FlightStatus status);

    List<FlightTrackingResponse> getActiveFlights();

    FlightTrackingResponse updateStatus(Long trackingId, StatusUpdateDTO dto, String requestingRole);

    FlightTrackingResponse updateLocation(Long trackingId, LocationUpdateDTO dto, String requestingRole);

    FlightTrackingResponse addDelay(Long trackingId, DelayUpdateDTO dto, String requestingRole);

    FlightTrackingResponse updateGate(Long trackingId, GateUpdateDTO dto, String requestingRole);

    FlightTrackingResponse markDeparted(Long trackingId, String requestingRole);

    FlightTrackingResponse markLanded(Long trackingId, String requestingRole);

    FlightTrackingResponse cancelFlight(Long trackingId, String reason, String requestingRole);

    void updateAllInAirFlightsLocation();
}
