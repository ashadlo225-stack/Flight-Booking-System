package com.flight.search.dto;

import java.math.BigDecimal;

public class FareDto {

    private Long id;
    private Long flightId;
    private String classType;
    private BigDecimal baseFare;
    private BigDecimal tax;
    private BigDecimal discount;
    private BigDecimal finalFare;
    private BigDecimal totalFare;
    private String currency;

    public FareDto() {
    }

    public FareDto(Long id, Long flightId, String classType, BigDecimal baseFare, BigDecimal tax, BigDecimal discount, BigDecimal finalFare, String currency) {
        this.id = id;
        this.flightId = flightId;
        this.classType = classType;
        this.baseFare = baseFare;
        this.tax = tax;
        this.discount = discount;
        this.finalFare = finalFare;
        this.totalFare = finalFare;
        this.currency = currency;
    }

    public FareDto(Long id, Long flightId, BigDecimal baseFare, BigDecimal tax, BigDecimal discount, BigDecimal finalFare, String currency) {
        this(id, flightId, "ECONOMY", baseFare, tax, discount, finalFare, currency);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getFlightId() {
        return flightId;
    }

    public void setFlightId(Long flightId) {
        this.flightId = flightId;
    }

    public String getClassType() {
        return classType != null ? classType : "ECONOMY";
    }

    public void setClassType(String classType) {
        this.classType = classType;
    }

    public BigDecimal getBaseFare() {
        return baseFare;
    }

    public void setBaseFare(BigDecimal baseFare) {
        this.baseFare = baseFare;
    }

    public BigDecimal getTax() {
        return tax;
    }

    public void setTax(BigDecimal tax) {
        this.tax = tax;
    }

    public BigDecimal getDiscount() {
        return discount;
    }

    public void setDiscount(BigDecimal discount) {
        this.discount = discount;
    }

    public BigDecimal getFinalFare() {
        if (finalFare != null) return finalFare;
        if (totalFare != null) return totalFare;
        return baseFare;
    }

    public void setFinalFare(BigDecimal finalFare) {
        this.finalFare = finalFare;
    }

    public BigDecimal getTotalFare() {
        if (totalFare != null) return totalFare;
        if (finalFare != null) return finalFare;
        return baseFare;
    }

    public void setTotalFare(BigDecimal totalFare) {
        this.totalFare = totalFare;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }
}
