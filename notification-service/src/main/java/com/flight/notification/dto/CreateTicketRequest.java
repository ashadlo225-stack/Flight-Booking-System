package com.flight.notification.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Customer ticket submission.
 *
 * {@code name} and {@code email} are intentionally NOT part of this contract: the
 * customer identity always comes from the verified access token. {@link JsonAlias}
 * keeps the legacy payload of the old in-memory endpoint (message / pnr) working.
 */
public class CreateTicketRequest {

    @NotBlank(message = "Subject is required")
    @Size(max = 250, message = "Subject must not exceed 250 characters")
    private String subject;

    @NotBlank(message = "Category is required")
    @Size(max = 40, message = "Category must not exceed 40 characters")
    private String category;

    @NotBlank(message = "Description is required")
    @Size(min = 10, max = 5000, message = "Description must be between 10 and 5000 characters")
    @JsonAlias({"message"})
    private String description;

    @Size(max = 60, message = "Booking reference must not exceed 60 characters")
    @JsonAlias({"pnr"})
    private String bookingReference;

    @Size(max = 20, message = "Priority must not exceed 20 characters")
    private String priority;

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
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

    public String getBookingReference() {
        return bookingReference;
    }

    public void setBookingReference(String bookingReference) {
        this.bookingReference = bookingReference;
    }

    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = priority;
    }
}
