package com.flight.flight.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class MealOptionResponse {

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
    private Integer inventoryLimit;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public MealOptionResponse() {
    }

    public MealOptionResponse(Long id, Long aircraftId, String aircraftModel, String name, String category,
                              String description, String dietaryClassification, BigDecimal price,
                              Boolean isComplimentary, Boolean available, Integer inventoryLimit,
                              LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.aircraftId = aircraftId;
        this.aircraftModel = aircraftModel;
        this.name = name;
        this.category = category;
        this.description = description;
        this.dietaryClassification = dietaryClassification;
        this.price = price;
        this.isComplimentary = isComplimentary;
        this.available = available;
        this.inventoryLimit = inventoryLimit;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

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
