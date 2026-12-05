package com.flight.flight.dto;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class AircraftResponse {

    private Long id;
    private String model;
    private String registrationNumber;
    private Integer totalCapacity;
    private String seatLayout;
    private List<SeatLayoutSection> layoutSections = new ArrayList<>();
    private String airline;
    private String status;
    private String operationalNotes;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public AircraftResponse() {
    }

    public AircraftResponse(Long id, String model, String registrationNumber, Integer totalCapacity,
                            String seatLayout, String airline, String status, String operationalNotes,
                            LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.model = model;
        this.registrationNumber = registrationNumber;
        this.totalCapacity = totalCapacity;
        this.seatLayout = seatLayout;
        this.airline = airline;
        this.status = status;
        this.operationalNotes = operationalNotes;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public String getRegistrationNumber() {
        return registrationNumber;
    }

    public void setRegistrationNumber(String registrationNumber) {
        this.registrationNumber = registrationNumber;
    }

    public Integer getTotalCapacity() {
        return totalCapacity;
    }

    public void setTotalCapacity(Integer totalCapacity) {
        this.totalCapacity = totalCapacity;
    }

    public String getSeatLayout() {
        return seatLayout;
    }

    public void setSeatLayout(String seatLayout) {
        this.seatLayout = seatLayout;
    }

    public List<SeatLayoutSection> getLayoutSections() {
        return layoutSections;
    }

    public void setLayoutSections(List<SeatLayoutSection> layoutSections) {
        this.layoutSections = layoutSections != null ? layoutSections : new ArrayList<>();
    }

    public String getAirline() {
        return airline;
    }

    public void setAirline(String airline) {
        this.airline = airline;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getOperationalNotes() {
        return operationalNotes;
    }

    public void setOperationalNotes(String operationalNotes) {
        this.operationalNotes = operationalNotes;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
