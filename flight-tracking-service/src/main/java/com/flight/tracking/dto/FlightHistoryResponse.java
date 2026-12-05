package com.flight.tracking.dto;

import java.util.ArrayList;
import java.util.List;

public class FlightHistoryResponse {

    private Long flightId;
    private String flightNumber;
    private List<HistoryPointDTO> history = new ArrayList<>();

    public FlightHistoryResponse() {
    }

    public FlightHistoryResponse(Long flightId, String flightNumber, List<HistoryPointDTO> history) {
        this.flightId = flightId;
        this.flightNumber = flightNumber;
        this.history = history != null ? history : new ArrayList<>();
    }

    public Long getFlightId() {
        return flightId;
    }

    public void setFlightId(Long flightId) {
        this.flightId = flightId;
    }

    public String getFlightNumber() {
        return flightNumber;
    }

    public void setFlightNumber(String flightNumber) {
        this.flightNumber = flightNumber;
    }

    public List<HistoryPointDTO> getHistory() {
        return history;
    }

    public void setHistory(List<HistoryPointDTO> history) {
        this.history = history;
    }
}
