package com.flight.flight.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "aircrafts")
public class Aircraft {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String model; // e.g. "Airbus A320neo", "Boeing 737 MAX 8", "Boeing 777-300ER"

    @Column(name = "registration_number", nullable = false, unique = true, length = 50)
    private String registrationNumber; // e.g. "VT-SKY-320", "VT-AIR-737"

    @Column(name = "total_capacity", nullable = false)
    private Integer totalCapacity; // e.g. 180, 250

    @Column(name = "seat_layout", nullable = false, length = 30)
    private String seatLayout = "3-3"; // "3-3", "2-2", "COMBINED"

    /**
     * JSON description of the row sections when {@link #seatLayout} is COMBINED.
     * Kept as text so the layout can be extended without a schema migration.
     */
    @Column(name = "layout_configuration", columnDefinition = "TEXT")
    private String layoutConfiguration;

    @Column(nullable = false, length = 100)
    private String airline = "SkyWings Airlines";

    @Column(nullable = false, length = 30)
    private String status = "ACTIVE"; // ACTIVE, MAINTENANCE, INACTIVE

    @Column(length = 255)
    private String operationalNotes;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public Aircraft() {
    }

    public Aircraft(Long id, String model, String registrationNumber, Integer totalCapacity,
                    String seatLayout, String airline, String status) {
        this.id = id;
        this.model = model;
        this.registrationNumber = registrationNumber;
        this.totalCapacity = totalCapacity;
        this.seatLayout = seatLayout;
        this.airline = airline;
        this.status = status;
    }

    public Aircraft(Long id, String model, String registrationNumber, Integer totalCapacity,
                    String seatLayout, String airline, String status, String operationalNotes) {
        this.id = id;
        this.model = model;
        this.registrationNumber = registrationNumber;
        this.totalCapacity = totalCapacity;
        this.seatLayout = seatLayout;
        this.airline = airline;
        this.status = status;
        this.operationalNotes = operationalNotes;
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
