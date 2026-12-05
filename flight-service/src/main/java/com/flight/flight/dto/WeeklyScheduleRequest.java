package com.flight.flight.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public class WeeklyScheduleRequest {

    @NotBlank(message = "Service number is required")
    private String serviceNumber;

    private String airline = "SkyWings Airlines";

    @NotBlank(message = "Source is required")
    private String source;

    @NotBlank(message = "Destination is required")
    private String destination;

    @NotNull(message = "Departure time is required")
    private LocalTime departureTime;

    @NotNull(message = "Arrival time is required")
    private LocalTime arrivalTime;

    private String duration;

    private Long aircraftId;
    private String aircraftModel;
    private String registrationNumber;

    @NotNull(message = "Base fare is required")
    private BigDecimal baseFare;

    @NotNull(message = "Total seats is required")
    private Integer totalSeats;

    public static class OperatingDaysDeserializer extends com.fasterxml.jackson.databind.JsonDeserializer<String> {
        @Override
        public String deserialize(com.fasterxml.jackson.core.JsonParser p, com.fasterxml.jackson.databind.DeserializationContext ctxt) throws java.io.IOException {
            if (p.currentToken() == com.fasterxml.jackson.core.JsonToken.START_ARRAY) {
                java.util.List<String> list = new java.util.ArrayList<>();
                while (p.nextToken() != com.fasterxml.jackson.core.JsonToken.END_ARRAY) {
                    list.add(p.getText());
                }
                return String.join(",", list);
            }
            return p.getText();
        }
    }

    // Can be comma separated "MONDAY,WEDNESDAY,FRIDAY" or received as list
    @com.fasterxml.jackson.databind.annotation.JsonDeserialize(using = OperatingDaysDeserializer.class)
    private String operatingDays;
    private List<String> operatingDaysList;

    @NotNull(message = "Start date is required")
    private LocalDate startDate;

    @NotNull(message = "End date is required")
    private LocalDate endDate;

    private String status = "ACTIVE";
    private String excludedDates;
    private Boolean generateFlightsNow = true;

    public WeeklyScheduleRequest() {
    }

    public String getServiceNumber() {
        return serviceNumber;
    }

    public void setServiceNumber(String serviceNumber) {
        this.serviceNumber = serviceNumber;
    }

    public String getAirline() {
        return airline;
    }

    public void setAirline(String airline) {
        this.airline = airline;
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

    public LocalTime getDepartureTime() {
        return departureTime;
    }

    public void setDepartureTime(LocalTime departureTime) {
        this.departureTime = departureTime;
    }

    public LocalTime getArrivalTime() {
        return arrivalTime;
    }

    public void setArrivalTime(LocalTime arrivalTime) {
        this.arrivalTime = arrivalTime;
    }

    public String getDuration() {
        return duration;
    }

    public void setDuration(String duration) {
        this.duration = duration;
    }

    public Long getAircraftId() {
        return aircraftId;
    }

    public void setAircraftId(Long aircraftId) {
        this.aircraftId = aircraftId;
    }

    public String getAircraftModel() {
        return aircraftModel;
    }

    public void setAircraftModel(String aircraftModel) {
        this.aircraftModel = aircraftModel;
    }

    public String getRegistrationNumber() {
        return registrationNumber;
    }

    public void setRegistrationNumber(String registrationNumber) {
        this.registrationNumber = registrationNumber;
    }

    public BigDecimal getBaseFare() {
        return baseFare;
    }

    public void setBaseFare(BigDecimal baseFare) {
        this.baseFare = baseFare;
    }

    public Integer getTotalSeats() {
        return totalSeats;
    }

    public void setTotalSeats(Integer totalSeats) {
        this.totalSeats = totalSeats;
    }

    public void setTotalCapacity(Integer totalCapacity) {
        this.totalSeats = totalCapacity;
    }

    public String getOperatingDays() {
        if (operatingDays != null && !operatingDays.isBlank()) {
            return operatingDays;
        }
        if (operatingDaysList != null && !operatingDaysList.isEmpty()) {
            return String.join(",", operatingDaysList);
        }
        return "";
    }

    public void setOperatingDays(String operatingDays) {
        this.operatingDays = operatingDays;
    }

    public void setScheduleCode(String code) {
        if (this.serviceNumber == null || this.serviceNumber.isBlank()) {
            this.serviceNumber = code;
        }
    }

    public void setFlightNumber(String flightNumber) {
        this.serviceNumber = flightNumber;
    }

    public void setOrigin(String origin) {
        this.source = origin;
    }

    public List<String> getOperatingDaysList() {
        return operatingDaysList;
    }

    public void setOperatingDaysList(List<String> operatingDaysList) {
        this.operatingDaysList = operatingDaysList;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getExcludedDates() {
        return excludedDates;
    }

    public void setExcludedDates(String excludedDates) {
        this.excludedDates = excludedDates;
    }

    public Boolean getGenerateFlightsNow() {
        return generateFlightsNow != null ? generateFlightsNow : true;
    }

    public void setGenerateFlightsNow(Boolean generateFlightsNow) {
        this.generateFlightsNow = generateFlightsNow;
    }
}
