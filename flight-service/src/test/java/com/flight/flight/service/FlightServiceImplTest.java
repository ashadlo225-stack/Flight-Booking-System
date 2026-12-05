package com.flight.flight.service;

import com.flight.flight.client.FareServiceClient;
import com.flight.flight.dto.FlightRequest;
import com.flight.flight.dto.FlightResponse;
import com.flight.flight.dto.FlightStatusUpdateRequest;
import com.flight.flight.entity.Flight;
import com.flight.flight.exception.DuplicateFlightException;
import com.flight.flight.exception.ResourceNotFoundException;
import com.flight.flight.messaging.FlightEventPublisher;
import com.flight.flight.repository.FlightRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FlightServiceImplTest {

    @Mock
    private FlightRepository flightRepository;

    @Mock
    private FlightEventPublisher flightEventPublisher;

    @Mock
    private FareServiceClient fareServiceClient;

    @InjectMocks
    private FlightServiceImpl flightService;

    private Flight sampleFlight;

    @BeforeEach
    void setUp() {
        sampleFlight = new Flight();
        sampleFlight.setId(1L);
        sampleFlight.setFlightNumber("SW-202");
        sampleFlight.setAirline("SkyWings");
        sampleFlight.setSource("DEL");
        sampleFlight.setDestination("BOM");
        sampleFlight.setDepartureDate(LocalDate.now().plusDays(3));
        sampleFlight.setDepartureTime(LocalTime.of(9, 0));
        sampleFlight.setArrivalDate(LocalDate.now().plusDays(3));
        sampleFlight.setArrivalTime(LocalTime.of(11, 15));
        sampleFlight.setDuration("2h 15m");
        sampleFlight.setTotalSeats(180);
        sampleFlight.setAvailableSeats(180);
        sampleFlight.setStatus("SCHEDULED");
    }

    @Test
    @DisplayName("createFlight - Successfully creates flight and publishes event")
    void testCreateFlight_Success() {
        FlightRequest request = new FlightRequest(
                "SW-202", "SkyWings", "DEL", "BOM",
                LocalDate.now().plusDays(3), LocalTime.of(9, 0),
                LocalDate.now().plusDays(3), LocalTime.of(11, 15),
                "2h 15m", 180, 180, "SCHEDULED"
        );

        when(flightRepository.existsByFlightNumber("SW-202")).thenReturn(false);
        when(flightRepository.save(any(Flight.class))).thenReturn(sampleFlight);

        FlightResponse response = flightService.createFlight(request);

        assertNotNull(response);
        assertEquals("SW-202", response.getFlightNumber());
        assertEquals("SkyWings", response.getAirline());
        verify(flightRepository, times(1)).save(any(Flight.class));
        verify(flightEventPublisher, times(1)).publishFlightCreated(any());
        // No price was supplied, so no fare is invented for the flight: the client is
        // handed a null price and refuses to write anything.
        verify(fareServiceClient, times(1)).syncEconomyFare(1L, null);
    }

    @Test
    @DisplayName("createFlight - Publishes the supplied base price to fare-service")
    void testCreateFlight_PublishesBasePriceAsFare() {
        FlightRequest request = new FlightRequest(
                "SW-303", "SkyWings", "DEL", "BOM",
                LocalDate.now().plusDays(3), LocalTime.of(9, 0),
                LocalDate.now().plusDays(3), LocalTime.of(11, 15),
                "2h 15m", 180, 180, "SCHEDULED"
        );
        request.setBasePrice(new java.math.BigDecimal("4500.00"));

        Flight saved = new Flight();
        saved.setId(42L);
        saved.setFlightNumber("SW-303");
        saved.setStatus("SCHEDULED");
        saved.setTotalSeats(180);
        saved.setAvailableSeats(180);

        when(flightRepository.existsByFlightNumber("SW-303")).thenReturn(false);
        when(flightRepository.save(any(Flight.class))).thenReturn(saved);
        when(fareServiceClient.syncEconomyFare(42L, new java.math.BigDecimal("4500.00"))).thenReturn(true);

        flightService.createFlight(request);

        verify(fareServiceClient, times(1)).syncEconomyFare(42L, new java.math.BigDecimal("4500.00"));
    }

    @Test
    @DisplayName("createFlight - A flight-service outage never fails the flight creation")
    void testCreateFlight_SurvivesFareServiceOutage() {
        FlightRequest request = new FlightRequest(
                "SW-404", "SkyWings", "DEL", "BOM",
                LocalDate.now().plusDays(3), LocalTime.of(9, 0),
                LocalDate.now().plusDays(3), LocalTime.of(11, 15),
                "2h 15m", 180, 180, "SCHEDULED"
        );
        request.setBasePrice(new java.math.BigDecimal("5200.00"));

        Flight saved = new Flight();
        saved.setId(43L);
        saved.setFlightNumber("SW-404");
        saved.setStatus("SCHEDULED");
        saved.setTotalSeats(180);
        saved.setAvailableSeats(180);

        when(flightRepository.existsByFlightNumber("SW-404")).thenReturn(false);
        when(flightRepository.save(any(Flight.class))).thenReturn(saved);
        when(fareServiceClient.syncEconomyFare(any(), any())).thenReturn(false);

        FlightResponse response = flightService.createFlight(request);

        assertNotNull(response);
        assertEquals("SW-404", response.getFlightNumber());
    }

    @Test
    @DisplayName("createFlight - Duplicate flight number throws DuplicateFlightException")
    void testCreateFlight_DuplicateNumber() {
        FlightRequest request = new FlightRequest();
        request.setFlightNumber("SW-202");
        request.setAirline("SkyWings");
        request.setSource("DEL");
        request.setDestination("BOM");
        request.setDepartureDate(LocalDate.now().plusDays(3));
        request.setDepartureTime(LocalTime.of(9, 0));
        request.setArrivalTime(LocalTime.of(11, 15));
        request.setTotalSeats(180);

        when(flightRepository.existsByFlightNumber("SW-202")).thenReturn(true);

        assertThrows(DuplicateFlightException.class, () -> flightService.createFlight(request));
        verify(flightRepository, never()).save(any(Flight.class));
    }

    @Test
    @DisplayName("getAllFlights - Returns list of all flights")
    void testGetAllFlights() {
        // The service now requests newest-first ordering through a Sort argument.
        when(flightRepository.findAll(any(org.springframework.data.domain.Sort.class)))
                .thenReturn(Arrays.asList(sampleFlight));

        List<FlightResponse> list = flightService.getAllFlights();

        assertNotNull(list);
        assertEquals(1, list.size());
        assertEquals("SW-202", list.get(0).getFlightNumber());
    }

    @Test
    @DisplayName("getFlightById - Returns flight by ID")
    void testGetFlightById_Success() {
        when(flightRepository.findById(1L)).thenReturn(Optional.of(sampleFlight));

        FlightResponse response = flightService.getFlightById(1L);

        assertNotNull(response);
        assertEquals(1L, response.getId());
    }

    @Test
    @DisplayName("getFlightById - Not found throws ResourceNotFoundException")
    void testGetFlightById_NotFound() {
        when(flightRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> flightService.getFlightById(99L));
    }

    @Test
    @DisplayName("getFlightByFlightNumber - Success returns flight")
    void testGetFlightByFlightNumber_Success() {
        when(flightRepository.findByFlightNumber("SW-202")).thenReturn(Optional.of(sampleFlight));

        FlightResponse response = flightService.getFlightByFlightNumber("SW-202");

        assertNotNull(response);
        assertEquals("SW-202", response.getFlightNumber());
    }

    @Test
    @DisplayName("searchFlights - Returns matching flights")
    void testSearchFlights() {
        LocalDate date = LocalDate.now().plusDays(3);
        when(flightRepository.findBySourceIgnoreCaseAndDestinationIgnoreCaseAndDepartureDate("DEL", "BOM", date))
                .thenReturn(Arrays.asList(sampleFlight));

        List<FlightResponse> list = flightService.searchFlights("DEL", "BOM", date);

        assertNotNull(list);
        assertEquals(1, list.size());
    }

    @Test
    @DisplayName("updateFlight - Updates existing flight")
    void testUpdateFlight_Success() {
        FlightRequest request = new FlightRequest(
                "SW-202", "SkyWings", "DEL", "BOM",
                LocalDate.now().plusDays(3), LocalTime.of(9, 0),
                LocalDate.now().plusDays(3), LocalTime.of(11, 15),
                "2h 15m", 180, 150, "SCHEDULED"
        );

        when(flightRepository.findById(1L)).thenReturn(Optional.of(sampleFlight));
        when(flightRepository.save(any(Flight.class))).thenReturn(sampleFlight);

        FlightResponse response = flightService.updateFlight(1L, request);

        assertNotNull(response);
        verify(flightRepository, times(1)).save(sampleFlight);
        verify(flightEventPublisher, times(1)).publishFlightUpdated(any());
        // An update without a price must not touch the published fare.
        verify(fareServiceClient, never()).syncEconomyFare(any(), any());
    }

    @Test
    @DisplayName("updateFlight - A new base price is republished to fare-service")
    void testUpdateFlight_RepublishesBasePrice() {
        FlightRequest request = new FlightRequest(
                "SW-202", "SkyWings", "DEL", "BOM",
                LocalDate.now().plusDays(3), LocalTime.of(9, 0),
                LocalDate.now().plusDays(3), LocalTime.of(11, 15),
                "2h 15m", 180, 150, "SCHEDULED"
        );
        request.setBasePrice(new java.math.BigDecimal("5000.00"));

        when(flightRepository.findById(1L)).thenReturn(Optional.of(sampleFlight));
        when(flightRepository.save(any(Flight.class))).thenReturn(sampleFlight);
        when(fareServiceClient.syncEconomyFare(1L, new java.math.BigDecimal("5000.00"))).thenReturn(true);

        flightService.updateFlight(1L, request);

        verify(fareServiceClient, times(1)).syncEconomyFare(1L, new java.math.BigDecimal("5000.00"));
    }

    @Test
    @DisplayName("deleteFlight - Deletes flight and publishes event")
    void testDeleteFlight_Success() {
        when(flightRepository.findById(1L)).thenReturn(Optional.of(sampleFlight));

        flightService.deleteFlight(1L);

        verify(flightRepository, times(1)).delete(sampleFlight);
        verify(flightEventPublisher, times(1)).publishFlightDeleted(any());
    }

    @Test
    @DisplayName("updateFlightStatus - Updates status of flight")
    void testUpdateFlightStatus_Success() {
        FlightStatusUpdateRequest request = new FlightStatusUpdateRequest();
        request.setStatus("DELAYED");

        when(flightRepository.findById(1L)).thenReturn(Optional.of(sampleFlight));
        when(flightRepository.save(any(Flight.class))).thenReturn(sampleFlight);

        FlightResponse response = flightService.updateFlightStatus(1L, request);

        assertNotNull(response);
        assertEquals("DELAYED", sampleFlight.getStatus());
        verify(flightRepository, times(1)).save(sampleFlight);
    }
}
