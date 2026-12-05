package com.flight.seat.dto;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class FlightCatalogDto {

    private Long id;
    private String flightNumber;
    private String source;
    private String destination;
    private LocalDate departureDate;
    private Integer totalSeats;
    private String status;
    private Long aircraftId;
    private String seatLayout;
    private String layoutConfiguration;
    private List<SeatLayoutSectionDto> layoutSections = new ArrayList<>();

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getFlightNumber() {
        return flightNumber;
    }

    public void setFlightNumber(String flightNumber) {
        this.flightNumber = flightNumber;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public LocalDate getDepartureDate() {
        return departureDate;
    }

    public void setDepartureDate(LocalDate departureDate) {
        this.departureDate = departureDate;
    }

    public Integer getTotalSeats() {
        return totalSeats;
    }

    public void setTotalSeats(Integer totalSeats) {
        this.totalSeats = totalSeats;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Long getAircraftId() {
        return aircraftId;
    }

    public void setAircraftId(Long aircraftId) {
        this.aircraftId = aircraftId;
    }

    public String getSeatLayout() {
        return seatLayout;
    }

    public void setSeatLayout(String seatLayout) {
        this.seatLayout = seatLayout;
    }

    public String getLayoutConfiguration() {
        return layoutConfiguration;
    }

    public void setLayoutConfiguration(String layoutConfiguration) {
        this.layoutConfiguration = layoutConfiguration;
    }

    public List<SeatLayoutSectionDto> getLayoutSections() {
        return layoutSections;
    }

    public void setLayoutSections(List<SeatLayoutSectionDto> layoutSections) {
        this.layoutSections = layoutSections != null ? layoutSections : new ArrayList<>();
    }
}
