package com.flight.seat.dto;

import java.util.ArrayList;
import java.util.List;

public class AircraftCatalogDto {

    private Long id;
    private String model;
    private String registrationNumber;
    private Integer totalCapacity;
    private String seatLayout;
    private String layoutConfiguration;
    private List<SeatLayoutSectionDto> layoutSections = new ArrayList<>();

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
