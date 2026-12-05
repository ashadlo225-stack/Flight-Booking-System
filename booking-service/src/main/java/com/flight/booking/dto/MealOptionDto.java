package com.flight.booking.dto;

import java.math.BigDecimal;

public class MealOptionDto {

    private Long id;
    private Long aircraftId;
    private String aircraftModel;
    private String name;
    private String category;
    private String description;
    private String dietaryClassification;
    private BigDecimal price;
    private Boolean isComplimentary;
    private Boolean available;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getDietaryClassification() {
        return dietaryClassification;
    }

    public void setDietaryClassification(String dietaryClassification) {
        this.dietaryClassification = dietaryClassification;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public Boolean getIsComplimentary() {
        return isComplimentary;
    }

    public void setIsComplimentary(Boolean isComplimentary) {
        this.isComplimentary = isComplimentary;
    }

    public Boolean getAvailable() {
        return available;
    }

    public void setAvailable(Boolean available) {
        this.available = available;
    }
}
