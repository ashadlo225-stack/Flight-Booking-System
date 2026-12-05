package com.flight.seat.dto;

/**
 * One row block of a combined cabin layout, as exposed by flight-service.
 * Row numbers are inclusive and sections must not overlap.
 */
public class SeatLayoutSectionDto {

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
