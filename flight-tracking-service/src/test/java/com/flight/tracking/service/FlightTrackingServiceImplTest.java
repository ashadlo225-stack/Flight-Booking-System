package com.flight.tracking.service;

import com.flight.tracking.dto.FlightTrackingRequest;
import com.flight.tracking.dto.FlightTrackingResponse;
import com.flight.tracking.dto.StatusUpdateDTO;
import com.flight.tracking.entity.FlightStatus;
import com.flight.tracking.entity.FlightTracking;
import com.flight.tracking.exception.ResourceNotFoundException;
import com.flight.tracking.exception.UnauthorizedException;
import com.flight.tracking.messaging.TrackingEventPublisher;
import com.flight.tracking.provider.FlightTrackingProvider;
import com.flight.tracking.repository.FlightTrackingHistoryRepository;
import com.flight.tracking.repository.FlightTrackingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FlightTrackingServiceImplTest {

    @Mock
    private FlightTrackingRepository trackingRepository;

    @Mock
    private FlightTrackingHistoryRepository historyRepository;

    @Mock
    private FlightTrackingProvider trackingProvider;

    @Mock
    private TrackingEventPublisher eventPublisher;

    @InjectMocks
    private FlightTrackingServiceImpl trackingService;

    private FlightTracking sampleTracking;

    @BeforeEach
    void setUp() {
        sampleTracking = new FlightTracking();
        sampleTracking.setId(1L);
        sampleTracking.setFlightId(10L);
        sampleTracking.setFlightNumber("SW-505");
        sampleTracking.setAirline("SkyWings");
        sampleTracking.setOrigin("DEL");
        sampleTracking.setDestination("BOM");
        sampleTracking.setStatus(FlightStatus.IN_AIR);
        sampleTracking.setGate("G4");
        sampleTracking.setTerminal("T3");
        sampleTracking.setScheduledDepartureTime(LocalDateTime.now().plusHours(1));
        sampleTracking.setScheduledArrivalTime(LocalDateTime.now().plusHours(3));
        sampleTracking.setLatitude(28.5562);
        sampleTracking.setLongitude(77.1000);
        sampleTracking.setAltitude(35000);
        sampleTracking.setSpeed(850);
        sampleTracking.setHeading(210);
        sampleTracking.setLastUpdated(LocalDateTime.now());
    }

    @Test
    @DisplayName("createTracking - Success when role is ADMIN")
    void testCreateTracking_Success() {
        FlightTrackingRequest request = new FlightTrackingRequest();
        request.setFlightId(10L);
        request.setFlightNumber("SW-505");
        request.setAirline("SkyWings");
        request.setOrigin("DEL");
        request.setDestination("BOM");
        request.setStatus(FlightStatus.IN_AIR);
        request.setLatitude(28.5562);
        request.setLongitude(77.1000);

        when(trackingRepository.findByFlightNumber("SW-505")).thenReturn(Optional.empty());
        when(trackingRepository.save(any(FlightTracking.class))).thenReturn(sampleTracking);

        FlightTrackingResponse response = trackingService.createTracking(request, "ADMIN");

        assertNotNull(response);
        assertEquals("SW-505", response.getFlightNumber());
        assertEquals(FlightStatus.IN_AIR, response.getStatus());
        verify(trackingRepository, times(1)).save(any(FlightTracking.class));
    }

    @Test
    @DisplayName("createTracking - Non-staff role throws UnauthorizedException")
    void testCreateTracking_Unauthorized() {
        FlightTrackingRequest request = new FlightTrackingRequest();
        request.setFlightNumber("SW-505");

        assertThrows(UnauthorizedException.class, () -> trackingService.createTracking(request, "CUSTOMER"));
        verify(trackingRepository, never()).save(any(FlightTracking.class));
    }

    @Test
    @DisplayName("getTrackingById - Success returns FlightTrackingResponse")
    void testGetTrackingById_Success() {
        when(trackingRepository.findById(1L)).thenReturn(Optional.of(sampleTracking));

        FlightTrackingResponse response = trackingService.getTrackingById(1L);

        assertNotNull(response);
        assertEquals(1L, response.getId());
        assertEquals("SW-505", response.getFlightNumber());
    }

    @Test
    @DisplayName("getTrackingById - Not found throws ResourceNotFoundException")
    void testGetTrackingById_NotFound() {
        when(trackingRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> trackingService.getTrackingById(99L));
    }

    @Test
    @DisplayName("getTrackingByFlightNumber - Success returns tracking")
    void testGetTrackingByFlightNumber_Success() {
        when(trackingRepository.findByFlightNumber("SW-505")).thenReturn(Optional.of(sampleTracking));

        FlightTrackingResponse response = trackingService.getTrackingByFlightNumber("SW-505");

        assertNotNull(response);
        assertEquals("SW-505", response.getFlightNumber());
    }

    @Test
    @DisplayName("getActiveFlights - Returns active flights in departure or flight state")
    void testGetActiveFlights() {
        when(trackingRepository.findByStatusIn(anyList())).thenReturn(Arrays.asList(sampleTracking));

        List<FlightTrackingResponse> list = trackingService.getActiveFlights();

        assertNotNull(list);
        assertEquals(1, list.size());
    }

    @Test
    @DisplayName("updateStatus - Updates status of flight")
    void testUpdateStatus_Success() {
        StatusUpdateDTO dto = new StatusUpdateDTO();
        dto.setStatus(FlightStatus.LANDED);
        dto.setReason("Landed on time");

        when(trackingRepository.findById(1L)).thenReturn(Optional.of(sampleTracking));
        when(trackingRepository.save(any(FlightTracking.class))).thenReturn(sampleTracking);

        FlightTrackingResponse response = trackingService.updateStatus(1L, dto, "AIRPORT_ADMIN");

        assertNotNull(response);
        assertEquals(FlightStatus.LANDED, sampleTracking.getStatus());
        verify(trackingRepository, times(1)).save(sampleTracking);
    }

    @Test
    @DisplayName("markDeparted - Sets flight status to DEPARTED")
    void testMarkDeparted_Success() {
        when(trackingRepository.findById(1L)).thenReturn(Optional.of(sampleTracking));
        when(trackingRepository.save(any(FlightTracking.class))).thenReturn(sampleTracking);

        FlightTrackingResponse response = trackingService.markDeparted(1L, "SUPPORT");

        assertNotNull(response);
        assertEquals(FlightStatus.DEPARTED, sampleTracking.getStatus());
        verify(trackingRepository, times(1)).save(sampleTracking);
    }
}
