package com.flight.notification.service;

import com.flight.notification.dto.*;
import com.flight.notification.security.RequestIdentity;

import java.util.List;

/**
 * Support ticket workflow: customer submission and self-service, plus the
 * support-side console operations (triage, reply, status, assignment, counts).
 *
 * Every method receives the already verified {@link RequestIdentity}; ticket
 * ownership and role checks are enforced here, on the server.
 */
public interface SupportTicketService {

    SupportTicketResponse createTicket(CreateTicketRequest request, RequestIdentity identity);

    List<SupportTicketResponse> getMyTickets(RequestIdentity identity);

    SupportTicketResponse getTicket(String ticketReference, RequestIdentity identity);

    SupportTicketResponse reply(String ticketReference, TicketReplyRequest request, RequestIdentity identity);

    SupportTicketResponse reopenTicket(String ticketReference, RequestIdentity identity);

    TicketPageResponse listTicketsForSupport(String search, String status, String priority, String category,
                                             String assignment, String sort, int page, int size,
                                             RequestIdentity identity);

    SupportTicketResponse updateStatus(String ticketReference, TicketStatusUpdateRequest request, RequestIdentity identity);

    SupportTicketResponse assignTicket(String ticketReference, TicketAssignmentRequest request, RequestIdentity identity);

    TicketDashboardResponse getDashboard(RequestIdentity identity);
}
