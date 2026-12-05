package com.flight.flight.util;

import com.flight.flight.dto.SeatLayoutSection;
import com.flight.flight.exception.InvalidFlightException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Normalizes and validates the seat layouts configured on aircraft and flights.
 *
 * <p>A layout is either a uniform arrangement ("3-3", "2-2") or "COMBINED",
 * where {@link SeatLayoutSection} entries describe the rows of each cabin. The
 * same rules are applied when an aircraft or a flight is created or edited so a
 * persisted layout can always be used to generate a seat map.</p>
 */
public final class SeatLayoutValidator {

    public static final String COMBINED = "COMBINED";

    private static final Set<String> CABINS =
            Set.of("ECONOMY", "PREMIUM_ECONOMY", "BUSINESS", "FIRST");

    private static final int MAX_ROWS = 200;

    private SeatLayoutValidator() {
    }

    /**
     * Normalizes a layout token: "3x3", "3X3" and "3-3" all become "3-3".
     *
     * @throws InvalidFlightException when the value is not a row arrangement
     */
    public static String normalizeLayout(String layout) {
        if (layout == null || layout.isBlank()) {
            return "3-3";
        }
        String normalized = layout.trim().toUpperCase(Locale.ROOT)
                .replace('X', '-')
                .replace('×', '-')
                .replace(" ", "");

        if ("COMBINED".equals(normalized)) {
            return COMBINED;
        }
        if (!normalized.matches("\\d+(-\\d+)+")) {
            throw new InvalidFlightException(
                    "Seat layout '" + layout + "' is not valid. Use rows such as 3-3, 2-2 or COMBINED.");
        }
        for (String part : normalized.split("-")) {
            int seats = Integer.parseInt(part);
            if (seats < 1 || seats > 10) {
                throw new InvalidFlightException(
                        "Each seat group must contain between 1 and 10 seats (received '" + layout + "').");
            }
        }
        return normalized;
    }

    /** Number of seats in one row of a uniform layout. */
    public static int seatsPerRow(String layout) {
        int seats = 0;
        for (String part : normalizeLayout(layout).split("-")) {
            seats += Integer.parseInt(part);
        }
        return seats;
    }

    /**
     * Validates combined layout sections and returns them in nose-to-tail order.
     * Row ranges must start at row 1 and be contiguous with no gaps or overlaps.
     */
    public static List<SeatLayoutSection> validateSections(List<SeatLayoutSection> sections) {
        if (sections == null || sections.isEmpty()) {
            throw new InvalidFlightException(
                    "A combined seat layout needs at least one row section.");
        }

        List<SeatLayoutSection> ordered = new ArrayList<>(sections);
        ordered.sort(Comparator.comparing(SeatLayoutSection::getFromRow,
                Comparator.nullsLast(Comparator.naturalOrder())));

        int expectedStart = 1;
        int previousEnd = 0;
        for (SeatLayoutSection section : ordered) {
            if (section == null) {
                throw new InvalidFlightException("Seat layout sections cannot be empty.");
            }
            if (section.getFromRow() == null || section.getToRow() == null) {
                throw new InvalidFlightException("Every seat layout section needs a start and end row.");
            }
            if (section.getFromRow() < 1) {
                throw new InvalidFlightException("Seat layout rows start at row 1.");
            }
            if (section.getToRow() < section.getFromRow()) {
                throw new InvalidFlightException(
                        "Seat layout section end row must not be before its start row.");
            }
            if (section.getToRow() > MAX_ROWS) {
                throw new InvalidFlightException(
                        "Seat layout cannot exceed " + MAX_ROWS + " rows.");
            }
            if (section.getFromRow() != expectedStart) {
                String reason = section.getFromRow() <= previousEnd
                        ? "overlaps the previous section"
                        : "leaves a gap after row " + previousEnd;
                throw new InvalidFlightException(
                        "Seat layout section starting at row " + section.getFromRow() + " " + reason + ".");
            }
            section.setLayout(normalizeLayout(section.getLayout()));
            if (COMBINED.equals(section.getLayout())) {
                throw new InvalidFlightException(
                        "A combined layout section must use a row layout such as 3-3 or 2-2.");
            }
            if (section.getCabin() == null || section.getCabin().isBlank()) {
                throw new InvalidFlightException("Every seat layout section needs a cabin.");
            }
            String cabin = section.getCabin().trim().toUpperCase(Locale.ROOT)
                    .replace(' ', '_');
            if (!CABINS.contains(cabin)) {
                throw new InvalidFlightException(
                        "Unknown cabin '" + section.getCabin() + "'. Use BUSINESS, PREMIUM_ECONOMY, ECONOMY or FIRST.");
            }
            section.setCabin(cabin);

            expectedStart = section.getToRow() + 1;
            previousEnd = section.getToRow();
        }

        return ordered;
    }

    /** Total number of seats produced by a combined layout. */
    public static int capacityOf(List<SeatLayoutSection> sections) {
        int capacity = 0;
        for (SeatLayoutSection section : validateSections(sections)) {
            int rows = section.getToRow() - section.getFromRow() + 1;
            capacity += rows * seatsPerRow(section.getLayout());
        }
        return capacity;
    }

    /**
     * Applies a validated layout to a request and returns the canonical layout
     * descriptor. When sections are supplied the capacity is authoritative.
     */
    public static String resolveLayout(String requestedLayout, List<SeatLayoutSection> sections,
                                       Integer requestedCapacity) {
        if (sections != null && !sections.isEmpty()) {
            int capacity = capacityOf(sections);
            if (requestedCapacity != null && requestedCapacity != capacity) {
                throw new InvalidFlightException(
                        "Total capacity " + requestedCapacity + " does not match the seat layout ("
                                + capacity + " seats).");
            }
            return COMBINED;
        }

        String layout = normalizeLayout(requestedLayout);
        if (COMBINED.equals(layout)) {
            throw new InvalidFlightException(
                    "A combined layout needs row sections describing each cabin.");
        }
        return layout;
    }
}
