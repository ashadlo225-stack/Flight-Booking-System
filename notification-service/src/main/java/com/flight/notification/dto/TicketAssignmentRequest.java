package com.flight.notification.dto;

import jakarta.validation.constraints.Size;

/**
 * Support-only assignment. With no agent id the ticket is assigned to the calling
 * agent; {@code unassign = true} releases the ticket back to the unassigned queue.
 */
public class TicketAssignmentRequest {

    private Long agentId;

    @Size(max = 150, message = "Agent name must not exceed 150 characters")
    private String agentName;

    private Boolean unassign = Boolean.FALSE;

    public Long getAgentId() {
        return agentId;
    }

    public void setAgentId(Long agentId) {
        this.agentId = agentId;
    }

    public String getAgentName() {
        return agentName;
    }

    public void setAgentName(String agentName) {
        this.agentName = agentName;
    }

    public Boolean getUnassign() {
        return unassign;
    }

    public void setUnassign(Boolean unassign) {
        this.unassign = unassign;
    }

    public boolean isUnassignRequested() {
        return Boolean.TRUE.equals(unassign);
    }
}
