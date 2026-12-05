package com.flight.notification.dto;

import com.flight.notification.entity.SupportTicket;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Ticket payload returned by every ticket endpoint.
 *
 * The same shape is used for list rows and for the detail view: {@link #messages} is
 * only populated for a single-ticket read, so list responses stay small.
 * {@link #allowedTransitions} is populated for support agents only.
 */
public class SupportTicketResponse {

    private Long id;
    private String ticketReference;
    private Long customerId;
    private String customerName;
    private String customerEmail;
    private String category;
    private String subject;
    private String description;
    private String priority;
    private String status;
    private String bookingReference;
    private Long assignedAgentId;
    private String assignedAgentName;
    private int reopenCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime resolvedAt;
    private LocalDateTime closedAt;
    private long messageCount;
    private boolean canReply;
    private boolean canReopen;
    private List<String> allowedTransitions = new ArrayList<>();
    private List<SupportTicketMessageResponse> messages;

    public SupportTicketResponse() {
    }

    public static SupportTicketResponse from(SupportTicket ticket) {
        SupportTicketResponse dto = new SupportTicketResponse();
        dto.id = ticket.getId();
        dto.ticketReference = ticket.getTicketReference();
        dto.customerId = ticket.getUserId();
        dto.customerName = ticket.getCustomerName();
        dto.customerEmail = ticket.getCustomerEmail();
        dto.category = ticket.getCategory() != null ? ticket.getCategory().name() : null;
        dto.subject = ticket.getSubject();
        dto.description = ticket.getDescription();
        dto.priority = ticket.getPriority() != null ? ticket.getPriority().name() : null;
        dto.status = ticket.getStatus() != null ? ticket.getStatus().name() : null;
        dto.bookingReference = ticket.getBookingReference();
        dto.assignedAgentId = ticket.getAssignedAgentId();
        dto.assignedAgentName = ticket.getAssignedAgentName();
        dto.reopenCount = ticket.getReopenCount();
        dto.createdAt = ticket.getCreatedAt();
        dto.updatedAt = ticket.getUpdatedAt();
        dto.resolvedAt = ticket.getResolvedAt();
        dto.closedAt = ticket.getClosedAt();
        return dto;
    }

    public Long getId() {
        return id;
    }

    public String getTicketReference() {
        return ticketReference;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public String getCustomerName() {
        return customerName;
    }

    public String getCustomerEmail() {
        return customerEmail;
    }

    public String getCategory() {
        return category;
    }

    public String getSubject() {
        return subject;
    }

    public String getDescription() {
        return description;
    }

    public String getPriority() {
        return priority;
    }

    public String getStatus() {
        return status;
    }

    public String getBookingReference() {
        return bookingReference;
    }

    public Long getAssignedAgentId() {
        return assignedAgentId;
    }

    public String getAssignedAgentName() {
        return assignedAgentName;
    }

    public int getReopenCount() {
        return reopenCount;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public LocalDateTime getResolvedAt() {
        return resolvedAt;
    }

    public LocalDateTime getClosedAt() {
        return closedAt;
    }

    public long getMessageCount() {
        return messageCount;
    }

    public void setMessageCount(long messageCount) {
        this.messageCount = messageCount;
    }

    public boolean isCanReply() {
        return canReply;
    }

    public void setCanReply(boolean canReply) {
        this.canReply = canReply;
    }

    public boolean isCanReopen() {
        return canReopen;
    }

    public void setCanReopen(boolean canReopen) {
        this.canReopen = canReopen;
    }

    public List<String> getAllowedTransitions() {
        return allowedTransitions;
    }

    public void setAllowedTransitions(List<String> allowedTransitions) {
        this.allowedTransitions = allowedTransitions;
    }

    public List<SupportTicketMessageResponse> getMessages() {
        return messages;
    }

    public void setMessages(List<SupportTicketMessageResponse> messages) {
        this.messages = messages;
    }
}
