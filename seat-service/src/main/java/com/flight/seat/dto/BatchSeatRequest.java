package com.flight.seat.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public class BatchSeatRequest {

    @NotNull(message = "Flight ID is required")
    private Long flightId;

    @NotNull(message = "Total rows is required")
    @Positive(message = "Total rows must be positive")
    private Integer rows;

    public BatchSeatRequest() {
    }

    public BatchSeatRequest(Long flightId, Integer rows) {
        this.flightId = flightId;
        this.rows = rows;
    }

    public Long getFlightId() {
        return flightId;
    }

    public void setFlightId(Long flightId) {
        this.flightId = flightId;
    }

    public Integer getRows() {
        return rows;
    }

    public void setRows(Integer rows) {
        this.rows = rows;
    }

    public Integer getTotalRows() {
        return rows;
    }

    public void setTotalRows(Integer totalRows) {
        this.rows = totalRows;
    }

    public void setEndRow(Integer endRow) {
        if (this.rows == null && endRow != null) {
            this.rows = endRow;
        }
    }
}
