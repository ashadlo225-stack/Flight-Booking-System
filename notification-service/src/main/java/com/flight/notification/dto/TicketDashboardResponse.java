package com.flight.notification.dto;

/**
 * Support console KPI counts. Every value is computed from the persisted tickets
 * with a single grouped database query - nothing is hardcoded on either side.
 */
public class TicketDashboardResponse {

    private long total;
    private long open;
    private long inProgress;
    private long awaitingCustomer;
    private long resolved;
    private long closed;
    private long unassigned;
    private long assignedToMe;

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public long getOpen() {
        return open;
    }

    public void setOpen(long open) {
        this.open = open;
    }

    public long getInProgress() {
        return inProgress;
    }

    public void setInProgress(long inProgress) {
        this.inProgress = inProgress;
    }

    public long getAwaitingCustomer() {
        return awaitingCustomer;
    }

    public void setAwaitingCustomer(long awaitingCustomer) {
        this.awaitingCustomer = awaitingCustomer;
    }

    public long getResolved() {
        return resolved;
    }

    public void setResolved(long resolved) {
        this.resolved = resolved;
    }

    public long getClosed() {
        return closed;
    }

    public void setClosed(long closed) {
        this.closed = closed;
    }

    public long getUnassigned() {
        return unassigned;
    }

    public void setUnassigned(long unassigned) {
        this.unassigned = unassigned;
    }

    public long getAssignedToMe() {
        return assignedToMe;
    }

    public void setAssignedToMe(long assignedToMe) {
        this.assignedToMe = assignedToMe;
    }
}
