package com.flight.flight.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "meal_options")
public class MealOption {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "aircraft_id")
    private Long aircraftId; // Nullable: specific aircraft or fleet-wide if null

    @Column(name = "aircraft_model", length = 100)
    private String aircraftModel;

    @Column(nullable = false, length = 150)
    private String name; // e.g. "Royal Vegetable Dum Biryani"

    @Column(nullable = false, length = 50)
    private String category; // VEGETARIAN, NON_VEGETARIAN, VEGAN, JAIN, GLUTEN_FREE, CHILD, NO_MEAL

    @Column(length = 500)
    private String description;

    @Column(name = "dietary_classification", nullable = false, length = 100)
    private String dietaryClassification; // e.g. "Pure Vegetarian", "Halal Poultry", "Strict Jain"

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price = BigDecimal.ZERO; // 0.00 for complimentary

    @Column(name = "is_complimentary", nullable = false)
    private Boolean isComplimentary = true;

    @Column(nullable = false)
    private Boolean available = true;

    @Column(name = "inventory_limit")
    private Integer inventoryLimit = 100;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public MealOption() {
    }

    public MealOption(Long id, Long aircraftId, String aircraftModel, String name, String category,
                      String description, String dietaryClassification, BigDecimal price,
                      Boolean isComplimentary, Boolean available, Integer inventoryLimit) {
        this.id = id;
        this.aircraftId = aircraftId;
        this.aircraftModel = aircraftModel;
        this.name = name;
        this.category = category != null ? category.toUpperCase() : "VEGETARIAN";
        this.description = description;
        this.dietaryClassification = dietaryClassification;
        this.price = price != null ? price : BigDecimal.ZERO;
        this.isComplimentary = isComplimentary != null ? isComplimentary : (this.price.compareTo(BigDecimal.ZERO) == 0);
        this.available = available != null ? available : true;
        this.inventoryLimit = inventoryLimit;
    }

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    // Getters and Setters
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
        this.category = category != null ? category.toUpperCase() : "VEGETARIAN";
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

    public Boolean isComplimentary() {
        return isComplimentary != null ? isComplimentary : false;
    }

    public void setComplimentary(Boolean complimentary) {
        this.isComplimentary = complimentary;
    }

    public Boolean getAvailable() {
        return available;
    }

    public Boolean isAvailable() {
        return available != null ? available : true;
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
