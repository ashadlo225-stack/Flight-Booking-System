package com.flight.tracking.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public class DelayUpdateDTO {

    @NotNull(message = "Delay minutes is required")
    @Min(value = 1, message = "Delay minutes must be positive")
    private Integer delayMinutes;

    private String reason;

    public DelayUpdateDTO() {
    }

    public Integer getDelayMinutes() {
        return delayMinutes;
    }

    public void setDelayMinutes(Integer delayMinutes) {
        this.delayMinutes = delayMinutes;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
