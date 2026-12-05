package com.flight.notification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A customer or support reply on a ticket. Internal notes are never shown to customers. */
public class TicketReplyRequest {

    @NotBlank(message = "Message body is required")
    @Size(max = 5000, message = "Message must not exceed 5000 characters")
    private String message;

    /** Support-only: store as an internal note that customers can never read. */
    private Boolean internalNote = Boolean.FALSE;

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public Boolean getInternalNote() {
        return internalNote;
    }

    public void setInternalNote(Boolean internalNote) {
        this.internalNote = internalNote;
    }

    public boolean isInternalNoteRequested() {
        return Boolean.TRUE.equals(internalNote);
    }
}
