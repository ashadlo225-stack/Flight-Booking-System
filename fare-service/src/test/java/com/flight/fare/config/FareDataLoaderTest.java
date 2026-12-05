package com.flight.fare.config;

import com.flight.fare.entity.Fare;
import com.flight.fare.repository.FareRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.CommandLineRunner;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FareDataLoaderTest {

    @Mock
    private FareRepository fareRepository;

    @Test
    @DisplayName("Seeds the sample fare for a flight that has none (e.g. a previously deleted fare)")
    void seedsMissingFare() throws Exception {
        when(fareRepository.existsByFlightId(anyLong())).thenReturn(false);

        CommandLineRunner runner = new FareDataLoader().loadSampleFares(fareRepository);
        runner.run();

        ArgumentCaptor<Fare> captor = ArgumentCaptor.forClass(Fare.class);
        verify(fareRepository, times(6)).save(captor.capture());

        Fare flightOne = captor.getAllValues().stream()
                .filter(f -> Long.valueOf(1L).equals(f.getFlightId()))
                .findFirst()
                .orElseThrow();

        assertEquals("ECONOMY", flightOne.getClassType());
        assertEquals(new BigDecimal("4500.00"), flightOne.getBaseFare());
        assertEquals(new BigDecimal("4800.00"), flightOne.getFinalFare());
        assertEquals("INR", flightOne.getCurrency());
    }

    @Test
    @DisplayName("Never touches a flight that already has a fare (no duplicate rows, existing price preserved)")
    void doesNotDuplicateExistingFares() throws Exception {
        when(fareRepository.existsByFlightId(anyLong())).thenReturn(true);

        CommandLineRunner runner = new FareDataLoader().loadSampleFares(fareRepository);
        runner.run();

        verify(fareRepository, never()).save(any(Fare.class));
    }
}
