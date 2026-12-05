package com.flight.notification.dto;

import com.flight.notification.entity.SupportTicketMessage;

import java.time.LocalDateTime;

/** One conversation entry returned to the UI. */
public class SupportTicketMessageResponse {

    private Long id;
    private Long authorId;
    private String authorName;
    private String authorRole;
    private String body;
    private boolean internalNote;
    private LocalDateTime createdAt;

    public SupportTicketMessageResponse() {
    }

    public static SupportTicketMessageResponse from(SupportTicketMessage message) {
        SupportTicketMessageResponse dto = new SupportTicketMessageResponse();
        dto.id = message.getId();
        dto.authorId = message.getAuthorId();
        dto.authorName = message.getAuthorName();
        dto.authorRole = message.getAuthorRole() != null ? message.getAuthorRole().name() : null;
        dto.body = message.getBody();
        dto.internalNote = message.isInternalNote();
        dto.createdAt = message.getCreatedAt();
        return dto;
    }

    public Long getId() {
        return id;
    }

    public Long getAuthorId() {
        return authorId;
    }

    public String getAuthorName() {
        return authorName;
    }

    public String getAuthorRole() {
        return authorRole;
    }

    public String getBody() {
        return body;
    }

    public boolean isInternalNote() {
        return internalNote;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
