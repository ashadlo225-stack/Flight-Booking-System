package com.flight.seat.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flight.seat.dto.AircraftCatalogDto;
import com.flight.seat.dto.FlightCatalogDto;
import com.flight.seat.dto.SeatLayoutSectionDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class SeatLayoutPlannerTest {

    private SeatLayoutPlanner planner;

    @BeforeEach
    void setUp() {
        planner = new SeatLayoutPlanner();
        ReflectionTestUtils.setField(planner, "objectMapper", new ObjectMapper());
    }

    private FlightCatalogDto flight(String layout, int seats) {
        FlightCatalogDto flight = new FlightCatalogDto();
        flight.setId(1L);
        flight.setSeatLayout(layout);
        flight.setTotalSeats(seats);
        return flight;
    }

    private SeatLayoutSectionDto section(int from, int to, String layout, String cabin) {
        SeatLayoutSectionDto section = new SeatLayoutSectionDto();
        section.setFromRow(from);
        section.setToRow(to);
        section.setLayout(layout);
        section.setCabin(cabin);
        return section;
    }

    private Map<Integer, String> rowsByNumber(List<SeatLayoutPlanner.SeatSeed> seats) {
        Map<Integer, String> rows = new TreeMap<>();
        for (SeatLayoutPlanner.SeatSeed seat : seats) {
            rows.merge(seat.getRow(), seat.getSeatNumber().replaceAll("\\d+", ""), String::concat);
        }
        return rows;
    }

    @Test
    @DisplayName("3-3 layout creates A-F per row and an aisle after C")
    void threeThreeLayout() {
        List<SeatLayoutPlanner.SeatSeed> seats = planner.plan(flight("3-3", 12), null);

        assertEquals(12, seats.size());
        assertEquals(Map.of(1, "ABCDEF", 2, "ABCDEF"), rowsByNumber(seats));
        assertEquals("1A", seats.get(0).getSeatNumber());
        assertEquals("3-3", SeatLayoutPlanner.normalizeLayout("3x3"));
    }

    @Test
    @DisplayName("2-2 layout creates A-D per row and an aisle after B")
    void twoTwoLayout() {
        List<SeatLayoutPlanner.SeatSeed> seats = planner.plan(flight("2-2", 8), null);

        assertEquals(8, seats.size());
        assertEquals(Map.of(1, "ABCD", 2, "ABCD"), rowsByNumber(seats));
    }

    @Test
    @DisplayName("Combined layout follows each persisted row section and cabin")
    void combinedLayoutFromStructuredSections() {
        FlightCatalogDto flight = flight("COMBINED", 20);
        flight.setLayoutSections(List.of(
                section(1, 2, "2-2", "BUSINESS"),
                section(3, 4, "3-3", "ECONOMY")));

        List<SeatLayoutPlanner.SeatSeed> seats = planner.plan(flight, null);

        assertEquals(20, seats.size());
        assertEquals(Map.of(1, "ABCD", 2, "ABCD", 3, "ABCDEF", 4, "ABCDEF"), rowsByNumber(seats));
        assertEquals("BUSINESS", seats.stream().filter(s -> s.getSeatNumber().startsWith("1")).findFirst().orElseThrow().getSeatClass());
        assertEquals("ECONOMY", seats.stream().filter(s -> s.getSeatNumber().startsWith("3")).findFirst().orElseThrow().getSeatClass());
        assertEquals(20, seats.stream().map(SeatLayoutPlanner.SeatSeed::getSeatNumber).distinct().count());
    }

    @Test
    @DisplayName("Combined layout still reads the legacy JSON column")
    void combinedLayoutFromLegacyJson() {
        FlightCatalogDto flight = flight("COMBINED", 16);
        flight.setLayoutConfiguration("[{\"fromRow\":1,\"toRow\":1,\"layout\":\"2-2\",\"cabin\":\"BUSINESS\"}," +
                "{\"fromRow\":2,\"toRow\":3,\"layout\":\"3-3\",\"cabin\":\"ECONOMY\"}]");

        List<SeatLayoutPlanner.SeatSeed> seats = planner.plan(flight, null);

        assertEquals(16, seats.size());
        assertEquals(Map.of(1, "ABCD", 2, "ABCDEF", 3, "ABCDEF"), rowsByNumber(seats));
    }

    @Test
    @DisplayName("A flight-level layout overrides the aircraft's combined layout")
    void flightLayoutOverridesAircraft() {
        AircraftCatalogDto aircraft = new AircraftCatalogDto();
        aircraft.setSeatLayout("COMBINED");
        aircraft.setTotalCapacity(20);
        aircraft.setLayoutSections(List.of(
                section(1, 2, "2-2", "BUSINESS"),
                section(3, 4, "3-3", "ECONOMY")));

        List<SeatLayoutPlanner.SeatSeed> seats = planner.plan(flight("2-2", 8), aircraft);

        assertEquals(8, seats.size());
        assertEquals(Map.of(1, "ABCD", 2, "ABCD"), rowsByNumber(seats));
    }

    @Test
    @DisplayName("Aircraft combined layout is used when the flight has no override")
    void aircraftCombinedLayout() {
        FlightCatalogDto flight = new FlightCatalogDto();
        flight.setTotalSeats(16);
        AircraftCatalogDto aircraft = new AircraftCatalogDto();
        aircraft.setSeatLayout("COMBINED");
        aircraft.setTotalCapacity(20);
        aircraft.setLayoutSections(List.of(
                section(1, 1, "2-2", "BUSINESS"),
                section(2, 3, "3-3", "ECONOMY")));

        List<SeatLayoutPlanner.SeatSeed> seats = planner.plan(flight, aircraft);

        assertEquals(16, seats.size());
        assertEquals(Map.of(1, "ABCD", 2, "ABCDEF", 3, "ABCDEF"), rowsByNumber(seats));
    }

    @Test
    @DisplayName("Capacity above the configured rows is filled without duplicate seat numbers")
    void capacityIsFilledContiguously() {
        FlightCatalogDto flight = flight("COMBINED", 14);
        flight.setLayoutSections(List.of(section(1, 2, "2-2", "BUSINESS")));

        List<SeatLayoutPlanner.SeatSeed> seats = planner.plan(flight, null);

        assertEquals(14, seats.size());
        assertEquals(14, seats.stream().map(SeatLayoutPlanner.SeatSeed::getSeatNumber).collect(Collectors.toSet()).size());
        assertEquals(Map.of(1, "ABCD", 2, "ABCD", 3, "ABCD", 4, "AB"), rowsByNumber(seats));
    }
}
