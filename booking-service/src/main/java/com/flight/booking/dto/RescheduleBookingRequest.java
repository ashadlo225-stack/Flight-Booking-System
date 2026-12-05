package com.flight.booking.dto;

import java.math.BigDecimal;
import java.util.List;

public class RescheduleBookingRequest {

    private Long newFlightId;
    private String newSeatNumber;
    private BigDecimal additionalFarePaid;
    private String paymentMethod;
    private List<ReschedulePassengerDto> passengers;

    public RescheduleBookingRequest() {
    }

    public RescheduleBookingRequest(Long newFlightId, String newSeatNumber, BigDecimal additionalFarePaid, String paymentMethod) {
        this.newFlightId = newFlightId;
        this.newSeatNumber = newSeatNumber;
        this.additionalFarePaid = additionalFarePaid;
        this.paymentMethod = paymentMethod;
    }

    public Long getNewFlightId() {
        return newFlightId;
    }

    public void setNewFlightId(Long newFlightId) {
        this.newFlightId = newFlightId;
    }

    public String getNewSeatNumber() {
        return newSeatNumber;
    }

    public void setNewSeatNumber(String newSeatNumber) {
        this.newSeatNumber = newSeatNumber;
    }

    public BigDecimal getAdditionalFarePaid() {
        return additionalFarePaid;
    }

    public void setAdditionalFarePaid(BigDecimal additionalFarePaid) {
        this.additionalFarePaid = additionalFarePaid;
    }

    public String getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(String paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public List<ReschedulePassengerDto> getPassengers() {
        return passengers;
    }

    public void setPassengers(List<ReschedulePassengerDto> passengers) {
        this.passengers = passengers;
    }
}
