package com.flight.notification.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * One entry of a support ticket conversation. Internal notes are stored in the
 * same table with {@code internalNote = true} and are filtered out of every
 * customer-facing response by the service layer.
 */
@Entity
@Table(name = "support_ticket_messages", indexes = {
        @Index(name = "idx_ticket_message_ticket", columnList = "ticket_id")
})
public class SupportTicketMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false)
    private SupportTicket ticket;

    @Column(name = "author_id")
    private Long authorId;

    @Column(name = "author_name", nullable = false, length = 150)
    private String authorName;

    @Enumerated(EnumType.STRING)
    @Column(name = "author_role", nullable = false, length = 20)
    private TicketAuthorRole authorRole = TicketAuthorRole.CUSTOMER;

    @Column(name = "body", nullable = false, columnDefinition = "TEXT")
    private String body;

    @Column(name = "internal_note", nullable = false)
    private boolean internalNote = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public SupportTicketMessage() {
    }

    public SupportTicketMessage(SupportTicket ticket, Long authorId, String authorName,
                                TicketAuthorRole authorRole, String body, boolean internalNote) {
        this.ticket = ticket;
        this.authorId = authorId;
        this.authorName = authorName;
        this.authorRole = authorRole;
        this.body = body;
        this.internalNote = internalNote;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public SupportTicket getTicket() {
        return ticket;
    }

    public void setTicket(SupportTicket ticket) {
        this.ticket = ticket;
    }

    public Long getAuthorId() {
        return authorId;
    }

    public void setAuthorId(Long authorId) {
        this.authorId = authorId;
    }

    public String getAuthorName() {
        return authorName;
    }

    public void setAuthorName(String authorName) {
        this.authorName = authorName;
    }

    public TicketAuthorRole getAuthorRole() {
        return authorRole;
    }

    public void setAuthorRole(TicketAuthorRole authorRole) {
        this.authorRole = authorRole;
    }

    public String getBody() {
        return body;
    }

    public void setBody(String body) {
        this.body = body;
    }

    public boolean isInternalNote() {
        return internalNote;
    }

    public void setInternalNote(boolean internalNote) {
        this.internalNote = internalNote;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
