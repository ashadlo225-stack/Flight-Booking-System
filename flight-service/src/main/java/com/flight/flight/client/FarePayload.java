package com.flight.flight.client;

import java.math.BigDecimal;

/**
 * Payload exchanged with fare-service (`POST /api/fares`, `PUT /api/fares/{id}`
 * and `GET /api/fares/flight/{flightId}`). Only the fields fare-service needs are
 * populated when sending; the rest are read back from its responses.
 */
public class FarePayload {

    private Long id;
    private Long flightId;
    private String classType;
    private BigDecimal baseFare;
    private BigDecimal tax;
    private BigDecimal discount;
    private BigDecimal finalFare;
    private String currency;

    public FarePayload() {
    }

    public FarePayload(Long flightId, String classType, BigDecimal baseFare, BigDecimal tax,
                       BigDecimal discount, String currency) {
        this.flightId = flightId;
        this.classType = classType;
        this.baseFare = baseFare;
        this.tax = tax;
        this.discount = discount;
        this.currency = currency;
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
        return classType;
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
        return finalFare;
    }

    public void setFinalFare(BigDecimal finalFare) {
        this.finalFare = finalFare;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }
}
