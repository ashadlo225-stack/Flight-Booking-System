package com.flight.seat.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flight.seat.client.FlightCatalogClient;
import com.flight.seat.dto.AircraftCatalogDto;
import com.flight.seat.dto.FlightCatalogDto;
import com.flight.seat.dto.SeatLayoutSectionDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Turns a persisted aircraft or flight seat layout into concrete seat rows.
 *
 * <p>Supported layouts are row arrangements such as 3-3 (six seats, aisle after
 * C), 2-2 (four seats, aisle after B) and any other dash-separated grouping such
 * as 3-4-3 used by the existing wide-body fleet. A combined layout is described
 * by row sections, so business rows can be 2-2 while economy rows are 3-3.</p>
 */
@Component
public class SeatLayoutPlanner {

    private static final Logger logger = LoggerFactory.getLogger(SeatLayoutPlanner.class);

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FlightCatalogClient flightCatalogClient;

    /**
     * Plans the complete inventory for one flight. Flight-level layout overrides
     * take precedence over the assigned aircraft's layout.
     */
    public List<SeatSeed> plan(FlightCatalogDto flight, AircraftCatalogDto aircraft) {
        List<SeatSeed> seats = new ArrayList<>();
        if (flight == null) {
            return seats;
        }

        List<LayoutSection> sections = sectionsOf(flight.getLayoutSections(), flight.getLayoutConfiguration());
        boolean flightDefinesLayout = hasText(flight.getSeatLayout())
                || hasText(flight.getLayoutConfiguration())
                || (flight.getLayoutSections() != null && !flight.getLayoutSections().isEmpty());
        if (sections.isEmpty() && !flightDefinesLayout && aircraft != null) {
            sections = sectionsOf(aircraft.getLayoutSections(), aircraft.getLayoutConfiguration());
        }
        String layout = hasText(flight.getSeatLayout())
                ? flight.getSeatLayout()
                : aircraft != null && hasText(aircraft.getSeatLayout()) ? aircraft.getSeatLayout() : "3-3";
        Integer totalSeats = flight.getTotalSeats() != null && flight.getTotalSeats() > 0
                ? flight.getTotalSeats()
                : aircraft != null ? aircraft.getTotalCapacity() : null;

        if (!sections.isEmpty()) {
            for (LayoutSection section : sections) {
                generateSection(seats, section);
            }
            if (totalSeats != null && seats.size() < totalSeats) {
                // A later capacity edit can leave the rows short. Fill the remainder
                // using the last section's arrangement so every seat is still real
                // persisted inventory rather than a gap.
                fillRemaining(seats, totalSeats, layoutOfLastSection(sections),
                        cabinOfLastSection(sections));
            }
            return seats;
        }

        String normalized = normalizeLayout(layout);
        List<String> columns = columnsFor(normalized);
        int capacity = totalSeats != null && totalSeats > 0 ? totalSeats : 180;
        int rows = Math.max(1, (int) Math.ceil((double) capacity / columns.size()));
        int businessRows = Math.max(1, Math.round(rows * 0.08f));
        int premiumRows = Math.max(1, Math.round(rows * 0.12f));

        int created = 0;
        for (int row = 1; row <= rows && created < capacity; row++) {
            String seatClass = row <= businessRows ? "BUSINESS"
                    : row <= businessRows + premiumRows ? "PREMIUM_ECONOMY" : "ECONOMY";
            for (String column : columns) {
                if (created >= capacity) {
                    break;
                }
                seats.add(new SeatSeed(row + column, row, seatClass));
                created++;
            }
        }
        return seats;
    }

    /** Repairs a legacy row where a flight had no layout and no aircraft. */
    public List<SeatSeed> planFallback(int totalSeats) {
        FlightCatalogDto flight = new FlightCatalogDto();
        flight.setTotalSeats(totalSeats > 0 ? totalSeats : 180);
        flight.setSeatLayout("3-3");
        return plan(flight, null);
    }

    private void generateSection(List<SeatSeed> seats, LayoutSection section) {
        if (section.getFromRow() == null || section.getToRow() == null) {
            return;
        }
        List<String> columns = columnsFor(normalizeLayout(section.getLayout()));
        String cabin = normalizeCabin(section.getCabin());
        for (int row = section.getFromRow(); row <= section.getToRow(); row++) {
            for (String column : columns) {
                seats.add(new SeatSeed(row + column, row, cabin));
            }
        }
    }

    private void fillRemaining(List<SeatSeed> seats, int capacity, String layout, String cabin) {
        List<String> columns = columnsFor(normalizeLayout(layout));
        int nextRow = seats.stream().mapToInt(SeatSeed::getRow).max().orElse(0) + 1;
        while (seats.size() < capacity) {
            for (String column : columns) {
                if (seats.size() >= capacity) {
                    break;
                }
                seats.add(new SeatSeed(nextRow + column, nextRow, cabin));
            }
            nextRow++;
        }
    }

    private String layoutOfLastSection(List<LayoutSection> sections) {
        return sections.get(sections.size() - 1).getLayout();
    }

    private String cabinOfLastSection(List<LayoutSection> sections) {
        return normalizeCabin(sections.get(sections.size() - 1).getCabin());
    }

    /** Normalizes "3x3", "3X3" and "3-3" to a dash separated arrangement. */
    public static String normalizeLayout(String layout) {
        if (!hasText(layout)) {
            return "3-3";
        }
        String normalized = layout.trim().toUpperCase(Locale.ROOT)
                .replace('X', '-')
                .replace('×', '-')
                .replace(" ", "");
        if (!normalized.matches("\\d+(-\\d+)+")) {
            return "3-3";
        }
        return normalized;
    }

    /** Columns A, B, C ... for the layout, numbered as one continuous alphabet. */
    public static List<String> columnsFor(String layout) {
        String normalized = normalizeLayout(layout);
        int seats = 0;
        for (String part : normalized.split("-")) {
            seats += Integer.parseInt(part);
        }
        List<String> columns = new ArrayList<>();
        for (int i = 0; i < seats; i++) {
            columns.add(String.valueOf((char) ('A' + i)));
        }
        return columns;
    }

    private static String normalizeCabin(String cabin) {
        if (!hasText(cabin)) {
            return "ECONOMY";
        }
        String normalized = cabin.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        return switch (normalized) {
            case "BUSINESS", "PREMIUM_ECONOMY", "ECONOMY", "FIRST" -> normalized;
            default -> "ECONOMY";
        };
    }

    /**
     * Reads structured sections when the API supplied them, falling back to the raw
     * JSON column for older records. Structured sections are what the flight/aircraft
     * response actually exposes, so combined layouts must use this path.
     */
    private List<LayoutSection> sectionsOf(List<SeatLayoutSectionDto> dtos, String json) {
        if (dtos != null && !dtos.isEmpty()) {
            List<LayoutSection> sections = new ArrayList<>();
            for (SeatLayoutSectionDto dto : dtos) {
                LayoutSection section = new LayoutSection();
                section.setFromRow(dto.getFromRow());
                section.setToRow(dto.getToRow());
                section.setLayout(dto.getLayout());
                section.setCabin(dto.getCabin());
                sections.add(section);
            }
            return sections;
        }
        return hasText(json) ? readSections(json) : new ArrayList<>();
    }

    private List<LayoutSection> readSections(String json) {
        try {
            LayoutSection[] sections = objectMapper.readValue(json, LayoutSection[].class);
            return sections != null ? List.of(sections) : new ArrayList<>();
        } catch (Exception e) {
            logger.warn("Seat layout configuration could not be read: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    /** A planned seat before it is persisted. */
    public static class SeatSeed {
        private final String seatNumber;
        private final int row;
        private final String seatClass;

        public SeatSeed(String seatNumber, int row, String seatClass) {
            this.seatNumber = seatNumber;
            this.row = row;
            this.seatClass = seatClass;
        }

        public String getSeatNumber() {
            return seatNumber;
        }

        public int getRow() {
            return row;
        }

        public String getSeatClass() {
            return seatClass;
        }
    }

    /** JSON shape stored in Aircraft.layoutConfiguration / Flight.layoutConfiguration. */
    public static class LayoutSection {
        private Integer fromRow;
        private Integer toRow;
        private String layout;
        private String cabin;

        public Integer getFromRow() {
            return fromRow;
        }

        public void setFromRow(Integer fromRow) {
            this.fromRow = fromRow;
        }

        public Integer getToRow() {
            return toRow;
        }

        public void setToRow(Integer toRow) {
            this.toRow = toRow;
        }

        public String getLayout() {
            return layout;
        }

        public void setLayout(String layout) {
            this.layout = layout;
        }

        public String getCabin() {
            return cabin;
        }

        public void setCabin(String cabin) {
            this.cabin = cabin;
        }
    }
}
