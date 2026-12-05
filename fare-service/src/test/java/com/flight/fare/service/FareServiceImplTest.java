package com.flight.fare.service;

import com.flight.fare.dto.FareRequest;
import com.flight.fare.dto.FareResponse;
import com.flight.fare.entity.Fare;
import com.flight.fare.exception.InvalidFareException;
import com.flight.fare.exception.ResourceNotFoundException;
import com.flight.fare.repository.FareRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FareServiceImplTest {

    @Mock
    private FareRepository fareRepository;

    @InjectMocks
    private FareServiceImpl fareService;

    private Fare sampleFare;

    @BeforeEach
    void setUp() {
        sampleFare = new Fare();
        sampleFare.setId(1L);
        sampleFare.setFlightId(10L);
        sampleFare.setClassType("ECONOMY");
        sampleFare.setBaseFare(new BigDecimal("4000.00"));
        sampleFare.setTax(new BigDecimal("500.00"));
        sampleFare.setDiscount(new BigDecimal("200.00"));
        sampleFare.setFinalFare(new BigDecimal("4300.00"));
        sampleFare.setCurrency("INR");
    }

    @Test
    @DisplayName("createFare - Success creates and calculates final fare")
    void testCreateFare_Success() {
        FareRequest request = new FareRequest(
                10L, "ECONOMY", new BigDecimal("4000.00"), new BigDecimal("500.00"),
                new BigDecimal("200.00"), "INR"
        );

        when(fareRepository.save(any(Fare.class))).thenReturn(sampleFare);

        FareResponse response = fareService.createFare(request);

        assertNotNull(response);
        assertEquals(10L, response.getFlightId());
        assertEquals(new BigDecimal("4300.00"), response.getFinalFare());
        verify(fareRepository, times(1)).save(any(Fare.class));
    }

    @Test
    @DisplayName("createFare - Negative base fare throws InvalidFareException")
    void testCreateFare_NegativeBaseFare() {
        FareRequest request = new FareRequest(
                10L, "ECONOMY", new BigDecimal("-100.00"), new BigDecimal("500.00"),
                BigDecimal.ZERO, "INR"
        );

        assertThrows(InvalidFareException.class, () -> fareService.createFare(request));
        verify(fareRepository, never()).save(any(Fare.class));
    }

    @Test
    @DisplayName("getAllFares - Returns list of all fares")
    void testGetAllFares() {
        when(fareRepository.findAll()).thenReturn(Arrays.asList(sampleFare));

        List<FareResponse> list = fareService.getAllFares();

        assertNotNull(list);
        assertEquals(1, list.size());
        assertEquals(1L, list.get(0).getId());
    }

    @Test
    @DisplayName("getFareById - Success returns FareResponse")
    void testGetFareById_Success() {
        when(fareRepository.findById(1L)).thenReturn(Optional.of(sampleFare));

        FareResponse response = fareService.getFareById(1L);

        assertNotNull(response);
        assertEquals(1L, response.getId());
    }

    @Test
    @DisplayName("getFareById - Not found throws ResourceNotFoundException")
    void testGetFareById_NotFound() {
        when(fareRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> fareService.getFareById(99L));
    }

    @Test
    @DisplayName("getFaresByFlightId - Returns list of fares for flight")
    void testGetFaresByFlightId_Success() {
        when(fareRepository.findByFlightId(10L)).thenReturn(Arrays.asList(sampleFare));

        List<FareResponse> list = fareService.getFaresByFlightId(10L);

        assertNotNull(list);
        assertEquals(1, list.size());
    }

    @Test
    @DisplayName("getFaresByFlightId - Throws ResourceNotFoundException when no fares found")
    void testGetFaresByFlightId_NotFound() {
        when(fareRepository.findByFlightId(99L)).thenReturn(Collections.emptyList());

        assertThrows(ResourceNotFoundException.class, () -> fareService.getFaresByFlightId(99L));
    }

    @Test
    @DisplayName("getFareByFlightIdAndClass - Returns fare for class")
    void testGetFareByFlightIdAndClass() {
        when(fareRepository.findByFlightIdAndClassType(10L, "ECONOMY")).thenReturn(Optional.of(sampleFare));

        FareResponse response = fareService.getFareByFlightIdAndClass(10L, "ECONOMY");

        assertNotNull(response);
        assertEquals("ECONOMY", response.getClassType());
    }

    @Test
    @DisplayName("getFaresByFlightId - Uses the flight identifier and returns its real base fare")
    void testGetFaresByFlightId_UsesFlightIdentifier() {
        when(fareRepository.findByFlightId(10L)).thenReturn(Arrays.asList(sampleFare));

        List<FareResponse> list = fareService.getFaresByFlightId(10L);

        assertEquals(1, list.size());
        assertEquals(10L, list.get(0).getFlightId());
        assertEquals(new BigDecimal("4000.00"), list.get(0).getBaseFare());
        assertEquals(new BigDecimal("4300.00"), list.get(0).getFinalFare());
        // The lookup must be keyed on the flight id, never on a list position or a flight number.
        verify(fareRepository, times(1)).findByFlightId(10L);
        verify(fareRepository, never()).findByFlightId(1L);
    }

    @Test
    @DisplayName("getFaresByFlightId - A flight without a fare fails explicitly instead of returning a zero fare")
    void testGetFaresByFlightId_MissingFareIsExplicit() {
        when(fareRepository.findByFlightId(99L)).thenReturn(Collections.emptyList());

        ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                () -> fareService.getFaresByFlightId(99L));

        assertTrue(ex.getMessage().contains("99"));
    }

    @Test
    @DisplayName("getFareByFlightIdAndClass - Falls back to the flight fare when the class row is missing")
    void testGetFareByFlightIdAndClass_FallsBackToFlightFare() {
        when(fareRepository.findByFlightIdAndClassType(10L, "BUSINESS")).thenReturn(Optional.empty());
        when(fareRepository.findByFlightId(10L)).thenReturn(Arrays.asList(sampleFare));

        FareResponse response = fareService.getFareByFlightIdAndClass(10L, "BUSINESS");

        assertNotNull(response);
        assertEquals(new BigDecimal("4000.00"), response.getBaseFare());
    }

    @Test
    @DisplayName("createFare - Persists the fare against the right flight")
    void testCreateFare_PersistsAgainstRightFlight() {
        FareRequest request = new FareRequest(
                77L, "ECONOMY", new BigDecimal("2800.00"), new BigDecimal("280.00"),
                new BigDecimal("140.00"), "INR"
        );

        when(fareRepository.save(any(Fare.class))).thenAnswer(invocation -> invocation.getArgument(0));

        FareResponse response = fareService.createFare(request);

        assertEquals(77L, response.getFlightId());
        assertEquals(new BigDecimal("2800.00"), response.getBaseFare());
        assertEquals(new BigDecimal("2940.00"), response.getFinalFare());
    }

    @Test
    @DisplayName("updateFare - Updates existing fare")
    void testUpdateFare_Success() {
        FareRequest request = new FareRequest(
                10L, "ECONOMY", new BigDecimal("4500.00"), new BigDecimal("500.00"),
                BigDecimal.ZERO, "INR"
        );

        when(fareRepository.findById(1L)).thenReturn(Optional.of(sampleFare));
        when(fareRepository.save(any(Fare.class))).thenReturn(sampleFare);

        FareResponse response = fareService.updateFare(1L, request);

        assertNotNull(response);
        verify(fareRepository, times(1)).save(sampleFare);
    }

    @Test
    @DisplayName("deleteFare - Deletes fare record")
    void testDeleteFare_Success() {
        when(fareRepository.findById(1L)).thenReturn(Optional.of(sampleFare));

        fareService.deleteFare(1L);

        verify(fareRepository, times(1)).delete(sampleFare);
    }
}
