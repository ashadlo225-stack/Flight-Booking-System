package com.flight.search.service;

import com.flight.search.client.FareClient;
import com.flight.search.client.FlightClient;
import com.flight.search.dto.FareDto;
import com.flight.search.dto.FlightDto;
import com.flight.search.dto.FlightSearchResult;
import com.flight.search.entity.FlightSearchIndex;
import com.flight.search.repository.FlightSearchRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SearchServiceImplTest {

    @Mock
    private FlightSearchRepository flightSearchRepository;

    @Mock
    private FlightClient flightClient;

    @Mock
    private FareClient fareClient;

    @InjectMocks
    private SearchServiceImpl searchService;

    private FlightSearchIndex sampleIndex;
    private FlightDto sampleFlight;
    private FareDto sampleFare;

    @BeforeEach
    void setUp() {
        sampleIndex = new FlightSearchIndex();
        sampleIndex.setId(1L);
        sampleIndex.setFlightId(10L);
        sampleIndex.setFlightNumber("SW-101");
        sampleIndex.setAirline("SkyWings");
        sampleIndex.setSource("DEL");
        sampleIndex.setDestination("BOM");
        sampleIndex.setDepartureDate(LocalDate.now().plusDays(2));
        sampleIndex.setDepartureTime(LocalTime.of(10, 0));
        sampleIndex.setArrivalTime(LocalTime.of(12, 15));
        sampleIndex.setAvailableSeats(50);
        sampleIndex.setFare(new BigDecimal("4500.00"));
        sampleIndex.setStatus("SCHEDULED");

        sampleFlight = new FlightDto();
        sampleFlight.setId(10L);
        sampleFlight.setFlightNumber("SW-101");
        sampleFlight.setAirline("SkyWings");
        sampleFlight.setSource("DEL");
        sampleFlight.setDestination("BOM");
        sampleFlight.setDepartureDate(LocalDate.now().plusDays(2));
        sampleFlight.setDepartureTime(LocalTime.of(10, 0));
        sampleFlight.setArrivalTime(LocalTime.of(12, 15));
        sampleFlight.setAvailableSeats(50);
        sampleFlight.setStatus("SCHEDULED");

        sampleFare = new FareDto();
        sampleFare.setId(1L);
        sampleFare.setFlightId(10L);
        sampleFare.setFinalFare(new BigDecimal("4500.00"));
    }

    @Test
    @DisplayName("searchFlights - Searches with source, destination, and departureDate")
    void testSearchFlights_AllCriteria() {
        LocalDate date = LocalDate.now().plusDays(2);
        when(flightSearchRepository.count()).thenReturn(10L);
        when(flightSearchRepository.findBySourceIgnoreCaseAndDestinationIgnoreCaseAndDepartureDate("DEL", "BOM", date))
                .thenReturn(Arrays.asList(sampleIndex));

        List<FlightSearchResult> results = searchService.searchFlights("DEL", "BOM", date);

        assertNotNull(results);
        assertEquals(1, results.size());
        assertEquals("SW-101", results.get(0).getFlightNumber());
        assertEquals(new BigDecimal("4500.00"), results.get(0).getFare());
    }

    @Test
    @DisplayName("searchFlights - Searches with source and destination only")
    void testSearchFlights_SourceAndDestination() {
        when(flightSearchRepository.count()).thenReturn(10L);
        when(flightSearchRepository.findBySourceIgnoreCaseAndDestinationIgnoreCase("DEL", "BOM"))
                .thenReturn(Arrays.asList(sampleIndex));

        List<FlightSearchResult> results = searchService.searchFlights("DEL", "BOM", null);

        assertNotNull(results);
        assertEquals(1, results.size());
    }

    @Test
    @DisplayName("searchFlights - Returns the soonest departure first with a deterministic tie-breaker")
    void testSearchFlights_OrdersByDeparture() {
        LocalDate date = LocalDate.now().plusDays(2);
        FlightSearchIndex later = new FlightSearchIndex();
        later.setId(2L);
        later.setFlightId(20L);
        later.setFlightNumber("SW-202");
        later.setAirline("SkyWings");
        later.setSource("DEL");
        later.setDestination("BOM");
        later.setDepartureDate(date);
        later.setDepartureTime(LocalTime.of(18, 30));
        later.setArrivalTime(LocalTime.of(20, 45));
        later.setAvailableSeats(40);
        later.setFare(new BigDecimal("5200.00"));
        later.setStatus("SCHEDULED");

        when(flightSearchRepository.count()).thenReturn(10L);
        when(flightSearchRepository.findBySourceIgnoreCaseAndDestinationIgnoreCaseAndDepartureDate("DEL", "BOM", date))
                .thenReturn(Arrays.asList(later, sampleIndex));

        List<FlightSearchResult> results = searchService.searchFlights("DEL", "BOM", date);

        assertEquals(2, results.size());
        assertEquals("SW-101", results.get(0).getFlightNumber());
        assertEquals("SW-202", results.get(1).getFlightNumber());
        assertTrue(results.get(0).getDepartureTime().isBefore(results.get(1).getDepartureTime()));
    }

    @Test
    @DisplayName("searchFlights - Filters out CANCELLED flights")
    void testSearchFlights_FiltersCancelled() {
        sampleIndex.setStatus("CANCELLED");
        when(flightSearchRepository.count()).thenReturn(10L);
        when(flightSearchRepository.findBySourceIgnoreCaseAndDestinationIgnoreCase("DEL", "BOM"))
                .thenReturn(Arrays.asList(sampleIndex));

        List<FlightSearchResult> results = searchService.searchFlights("DEL", "BOM", null);

        assertNotNull(results);
        assertTrue(results.isEmpty());
    }

    @Test
    @DisplayName("searchFlights - duplicate index rows collapse to one scheduled instance")
    void testSearchFlights_DeduplicatesByFlightId() {
        FlightSearchIndex duplicate = new FlightSearchIndex();
        duplicate.setId(99L);
        duplicate.setFlightId(10L);
        duplicate.setFlightNumber("SW-101");
        duplicate.setAirline("SkyWings");
        duplicate.setSource("DEL");
        duplicate.setDestination("BOM");
        duplicate.setDepartureDate(sampleIndex.getDepartureDate());
        duplicate.setDepartureTime(LocalTime.of(10, 0));
        duplicate.setArrivalTime(LocalTime.of(12, 15));
        duplicate.setAvailableSeats(50);
        duplicate.setFare(new BigDecimal("4500.00"));
        duplicate.setStatus("SCHEDULED");

        when(flightSearchRepository.count()).thenReturn(10L);
        when(flightSearchRepository.findBySourceIgnoreCaseAndDestinationIgnoreCase("DEL", "BOM"))
                .thenReturn(Arrays.asList(sampleIndex, duplicate));

        List<FlightSearchResult> results = searchService.searchFlights("DEL", "BOM", null);

        assertEquals(1, results.size());
        assertEquals(1, results.stream().map(FlightSearchResult::getFlightId).distinct().count());
    }

    @Test
    @DisplayName("searchFlights - fully booked flights are not bookable results")
    void testSearchFlights_ExcludesFullyBooked() {
        sampleIndex.setAvailableSeats(0);
        when(flightSearchRepository.count()).thenReturn(10L);
        when(flightSearchRepository.findBySourceIgnoreCaseAndDestinationIgnoreCase("DEL", "BOM"))
                .thenReturn(Arrays.asList(sampleIndex));

        assertTrue(searchService.searchFlights("DEL", "BOM", null).isEmpty());
    }

    @Test
    @DisplayName("searchFlights - a different travel date is never returned")
    void testSearchFlights_ExcludesDifferentDate() {
        when(flightSearchRepository.count()).thenReturn(10L);
        when(flightSearchRepository.findBySourceIgnoreCaseAndDestinationIgnoreCaseAndDepartureDate(any(), any(), any()))
                .thenReturn(Arrays.asList(sampleIndex));

        assertTrue(searchService.searchFlights("DEL", "BOM", LocalDate.now().plusDays(3)).isEmpty());
    }

    @Test
    @DisplayName("syncFlightData - Successfully syncs flights and fares into search index")
    void testSyncFlightData_Success() {
        when(flightClient.getAllFlights()).thenReturn(Arrays.asList(sampleFlight));
        when(fareClient.getFaresByFlightId(10L)).thenReturn(Arrays.asList(sampleFare));
        when(flightSearchRepository.findByFlightId(10L)).thenReturn(Optional.of(sampleIndex));

        searchService.syncFlightData();

        verify(flightSearchRepository, times(1)).save(any(FlightSearchIndex.class));
    }

    @Test
    @DisplayName("updateOrIndexFlight - Indexes single flight with latest fares")
    void testUpdateOrIndexFlight_Success() {
        when(flightClient.getFlightById(10L)).thenReturn(sampleFlight);
        when(fareClient.getFaresByFlightId(10L)).thenReturn(Arrays.asList(sampleFare));
        when(flightSearchRepository.findByFlightId(10L)).thenReturn(Optional.empty());

        searchService.updateOrIndexFlight(10L);

        verify(flightSearchRepository, times(1)).save(any(FlightSearchIndex.class));
    }

    @Test
    @DisplayName("removeFlightFromIndex - Deletes flight from index")
    void testRemoveFlightFromIndex_Success() {
        searchService.removeFlightFromIndex(10L);

        verify(flightSearchRepository, times(1)).deleteByFlightId(10L);
    }
}
