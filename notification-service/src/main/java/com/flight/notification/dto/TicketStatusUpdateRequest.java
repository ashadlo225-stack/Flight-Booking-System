package com.flight.notification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Support-only status change. The transition itself is validated by the service. */
public class TicketStatusUpdateRequest {

    @NotBlank(message = "Target status is required")
    @Size(max = 30, message = "Status must not exceed 30 characters")
    private String status;

    /** Optional public note recorded in the conversation together with the status change. */
    @Size(max = 2000, message = "Note must not exceed 2000 characters")
    private String note;

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
