package com.flight.flight.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public class MealOptionRequest {

    private Long aircraftId;
    private String aircraftModel;

    @NotBlank(message = "Meal name is required")
    private String name;

    @NotBlank(message = "Category is required")
    private String category; // VEGETARIAN, NON_VEGETARIAN, VEGAN, JAIN, GLUTEN_FREE, CHILD, NO_MEAL

    private String description;

    @NotBlank(message = "Dietary classification is required")
    private String dietaryClassification;

    @NotNull(message = "Price is required")
    private BigDecimal price = BigDecimal.ZERO;

    private Boolean isComplimentary = true;
    private Boolean available = true;
    private Integer inventoryLimit = 100;

    public MealOptionRequest() {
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

    public void setIsComplimentary(Boolean complimentary) {
        isComplimentary = complimentary;
    }

    public Boolean getAvailable() {
        return available;
    }

    public void setAvailable(Boolean available) {
        this.available = available;
    }

    public Integer getInventoryLimit() {
        return inventoryLimit;
    }

    public void setInventoryLimit(Integer inventoryLimit) {
        this.inventoryLimit = inventoryLimit;
    }
}
