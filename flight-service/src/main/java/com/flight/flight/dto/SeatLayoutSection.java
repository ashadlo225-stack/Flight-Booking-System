package com.flight.flight.dto;

/**
 * One contiguous block of rows in a combined cabin layout.
 *
 * <p>Example: rows 1-10 in a 2-2 business cabin, rows 11-30 in a 3-3 economy
 * cabin. The row numbers are inclusive and sections must not overlap.</p>
 */
public class SeatLayoutSection {

    private Integer fromRow;
    private Integer toRow;
    /** Seat arrangement for these rows, for example "3-3" or "2-2". */
    private String layout;
    /** Cabin these rows belong to: BUSINESS, PREMIUM_ECONOMY, ECONOMY or FIRST. */
    private String cabin;

    public SeatLayoutSection() {
    }

    public SeatLayoutSection(Integer fromRow, Integer toRow, String layout, String cabin) {
        this.fromRow = fromRow;
        this.toRow = toRow;
        this.layout = layout;
        this.cabin = cabin;
    }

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
