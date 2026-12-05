package com.flight.flight.client;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FareServiceClientTest {

    private static final String BASE_URL = "lb://FARE-SERVICE/api/fares";

    @Mock
    private RestTemplate restTemplate;

    @InjectMocks
    private FareServiceClient fareServiceClient;

    @Test
    @DisplayName("Creates the ECONOMY fare when the flight has none, using the 10%/5% convention")
    void createsFareUsingDocumentedConvention() {
        when(restTemplate.getForObject(BASE_URL + "/flight/{flightId}", FarePayload[].class, 42L))
                .thenReturn(new FarePayload[0]);

        boolean synced = fareServiceClient.syncEconomyFare(42L, new BigDecimal("4500.00"));

        assertTrue(synced);

        ArgumentCaptor<FarePayload> captor = ArgumentCaptor.forClass(FarePayload.class);
        verify(restTemplate).postForObject(eq(BASE_URL), captor.capture(), eq(FarePayload.class));

        FarePayload sent = captor.getValue();
        assertEquals(42L, sent.getFlightId());
        assertEquals("ECONOMY", sent.getClassType());
        assertEquals(new BigDecimal("4500.00"), sent.getBaseFare());
        assertEquals(new BigDecimal("450.00"), sent.getTax());
        assertEquals(new BigDecimal("225.00"), sent.getDiscount());
        assertEquals("INR", sent.getCurrency());
    }

    @Test
    @DisplayName("Updates the existing fare instead of creating a duplicate")
    void updatesExistingFare() {
        FarePayload existing = new FarePayload();
        existing.setId(7L);
        existing.setFlightId(42L);

        when(restTemplate.getForObject(BASE_URL + "/flight/{flightId}", FarePayload[].class, 42L))
                .thenReturn(new FarePayload[]{existing});

        assertTrue(fareServiceClient.syncEconomyFare(42L, new BigDecimal("5200.00")));

        verify(restTemplate).put(eq(BASE_URL + "/{id}"), any(FarePayload.class), eq(7L));
        verify(restTemplate, never()).postForObject(anyString(), any(), any());
    }

    @Test
    @DisplayName("A missing fare (404) is still created")
    void createsFareWhenLookupReturnsNotFound() {
        when(restTemplate.getForObject(BASE_URL + "/flight/{flightId}", FarePayload[].class, 42L))
                .thenThrow(HttpClientErrorException.create(
                        HttpStatus.NOT_FOUND, "Not Found", HttpHeaders.EMPTY, null, null));

        assertTrue(fareServiceClient.syncEconomyFare(42L, new BigDecimal("3800.00")));

        verify(restTemplate).postForObject(eq(BASE_URL), any(FarePayload.class), eq(FarePayload.class));
    }

    @Test
    @DisplayName("No price means no fare is written")
    void ignoresMissingOrNonPositivePrice() {
        assertFalse(fareServiceClient.syncEconomyFare(42L, null));
        assertFalse(fareServiceClient.syncEconomyFare(42L, BigDecimal.ZERO));
        assertFalse(fareServiceClient.syncEconomyFare(null, new BigDecimal("4500.00")));
        verifyNoInteractions(restTemplate);
    }

    @Test
    @DisplayName("A fare-service outage never propagates to the flight request")
    void survivesFareServiceOutage() {
        when(restTemplate.getForObject(BASE_URL + "/flight/{flightId}", FarePayload[].class, 42L))
                .thenThrow(new RestClientException("connection refused"));

        assertFalse(fareServiceClient.syncEconomyFare(42L, new BigDecimal("4500.00")));
    }
}
