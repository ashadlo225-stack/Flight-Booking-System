package com.flight.booking.dto;

import jakarta.validation.constraints.NotBlank;

public class CancellationReviewRequest {

    @NotBlank(message = "Decision is required (APPROVE or REJECT)")
    private String decision; // APPROVE or REJECT

    private String remarks;

    public CancellationReviewRequest() {
    }

    public CancellationReviewRequest(String decision, String remarks) {
        this.decision = decision;
        this.remarks = remarks;
    }

    public String getDecision() {
        return decision;
    }

    public void setDecision(String decision) {
        this.decision = decision;
    }

    public String getRemarks() {
        return remarks;
    }

    public void setRemarks(String remarks) {
        this.remarks = remarks;
    }
}
