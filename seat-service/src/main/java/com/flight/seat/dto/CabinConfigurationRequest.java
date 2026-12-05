package com.flight.seat.dto;

import jakarta.validation.constraints.NotNull;

public class CabinConfigurationRequest {

    @NotNull(message = "Flight ID is required")
    private Long flightId;

    private Integer businessSeats = 20;
    private Integer premiumEconomySeats = 30;
    private Integer economySeats = 100;
    private Integer columnsPerRow = 6;
    private Boolean clearExisting = true;

    public CabinConfigurationRequest() {
    }

    public CabinConfigurationRequest(Long flightId, Integer businessSeats, Integer premiumEconomySeats, Integer economySeats, Integer columnsPerRow, Boolean clearExisting) {
        this.flightId = flightId;
        this.businessSeats = businessSeats;
        this.premiumEconomySeats = premiumEconomySeats;
        this.economySeats = economySeats;
        this.columnsPerRow = columnsPerRow;
        this.clearExisting = clearExisting;
    }

    public Long getFlightId() {
        return flightId;
    }

    public void setFlightId(Long flightId) {
        this.flightId = flightId;
    }

    public Integer getBusinessSeats() {
        return businessSeats != null ? businessSeats : 20;
    }

    public void setBusinessSeats(Integer businessSeats) {
        this.businessSeats = businessSeats;
    }

    public Integer getPremiumEconomySeats() {
        return premiumEconomySeats != null ? premiumEconomySeats : 30;
    }

    public void setPremiumEconomySeats(Integer premiumEconomySeats) {
        this.premiumEconomySeats = premiumEconomySeats;
    }

    public Integer getEconomySeats() {
        return economySeats != null ? economySeats : 100;
    }

    public void setEconomySeats(Integer economySeats) {
        this.economySeats = economySeats;
    }

    public Integer getColumnsPerRow() {
        return columnsPerRow != null && columnsPerRow > 0 ? columnsPerRow : 6;
    }

    public void setColumnsPerRow(Integer columnsPerRow) {
        this.columnsPerRow = columnsPerRow;
    }

    public Boolean getClearExisting() {
        return clearExisting != null ? clearExisting : true;
    }

    public void setClearExisting(Boolean clearExisting) {
        this.clearExisting = clearExisting;
    }
}
