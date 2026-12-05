package com.flight.notification.controller;

import com.flight.notification.dto.*;
import com.flight.notification.security.RequestIdentity;
import com.flight.notification.security.TicketIdentityResolver;
import com.flight.notification.service.SupportTicketService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Support ticket API.
 *
 * Customer endpoints let an authenticated customer work on their own tickets;
 * the support console endpoints require the support/admin role. The caller's
 * identity is always resolved from the verified access token, so no request can
 * claim to be another customer.
 */
@RestController
@RequestMapping({"/api/notifications/support", "/notifications/support"})
public class SupportTicketController {

    private static final Logger logger = LoggerFactory.getLogger(SupportTicketController.class);

    private final SupportTicketService supportTicketService;
    private final TicketIdentityResolver identityResolver;

    public SupportTicketController(SupportTicketService supportTicketService,
                                   TicketIdentityResolver identityResolver) {
        this.supportTicketService = supportTicketService;
        this.identityResolver = identityResolver;
    }

    // ---------------------------------------------------------------- customer

    /** Raise a ticket. The customer is taken from the token, never from the body. */
    @PostMapping("/tickets")
    public ResponseEntity<SupportTicketResponse> createTicket(@Valid @RequestBody CreateTicketRequest request,
                                                              HttpServletRequest httpRequest) {
        RequestIdentity identity = identityResolver.requireIdentity(httpRequest);
        SupportTicketResponse created = supportTicketService.createTicket(request, identity);
        logger.info("Support ticket {} created by user {}", created.getTicketReference(), identity.userId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /** Backwards-compatible alias of POST /tickets used by the previously shipped page. */
    @PostMapping("/ticket")
    public ResponseEntity<SupportTicketResponse> createTicketLegacy(@Valid @RequestBody CreateTicketRequest request,
                                                                    HttpServletRequest httpRequest) {
        return createTicket(request, httpRequest);
    }

    /** Tickets owned by the calling customer. */
    @GetMapping("/tickets/my")
    public ResponseEntity<List<SupportTicketResponse>> getMyTickets(HttpServletRequest httpRequest) {
        return ResponseEntity.ok(supportTicketService.getMyTickets(identityResolver.requireIdentity(httpRequest)));
    }

    // ---------------------------------------------------------------- support console

    /** Paginated, filtered ticket queue for support agents. */
    @GetMapping("/tickets")
    public ResponseEntity<TicketPageResponse> listTickets(
            @RequestParam(value = "search", defaultValue = "") String search,
            @RequestParam(value = "status", defaultValue = "*") String status,
            @RequestParam(value = "priority", defaultValue = "*") String priority,
            @RequestParam(value = "category", defaultValue = "*") String category,
            @RequestParam(value = "assignment", defaultValue = "ALL") String assignment,
            @RequestParam(value = "sort", defaultValue = "NEWEST") String sort,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            HttpServletRequest httpRequest) {
        RequestIdentity identity = identityResolver.requireIdentity(httpRequest);
        return ResponseEntity.ok(supportTicketService.listTicketsForSupport(
                search, status, priority, category, assignment, sort, page, size, identity));
    }

    /** Ticket dashboard counts, computed from the database. */
    @GetMapping("/tickets/dashboard")
    public ResponseEntity<TicketDashboardResponse> getDashboard(HttpServletRequest httpRequest) {
        return ResponseEntity.ok(supportTicketService.getDashboard(identityResolver.requireIdentity(httpRequest)));
    }

    /** Full ticket detail: own ticket for a customer, any ticket for a support agent. */
    @GetMapping("/tickets/{ticketReference}")
    public ResponseEntity<SupportTicketResponse> getTicket(@PathVariable String ticketReference,
                                                           HttpServletRequest httpRequest) {
        return ResponseEntity.ok(supportTicketService.getTicket(ticketReference,
                identityResolver.requireIdentity(httpRequest)));
    }

    /** Customer or support reply. Internal notes are rejected for customers. */
    @PostMapping("/tickets/{ticketReference}/messages")
    public ResponseEntity<SupportTicketResponse> reply(@PathVariable String ticketReference,
                                                       @Valid @RequestBody TicketReplyRequest request,
                                                       HttpServletRequest httpRequest) {
        return ResponseEntity.ok(supportTicketService.reply(ticketReference, request,
                identityResolver.requireIdentity(httpRequest)));
    }

    /** Reopen a resolved/closed ticket (owner or agent). */
    @PostMapping("/tickets/{ticketReference}/reopen")
    public ResponseEntity<SupportTicketResponse> reopen(@PathVariable String ticketReference,
                                                        HttpServletRequest httpRequest) {
        return ResponseEntity.ok(supportTicketService.reopenTicket(ticketReference,
                identityResolver.requireIdentity(httpRequest)));
    }

    /** Support-only status change, validated against the ticket lifecycle. */
    @PatchMapping("/tickets/{ticketReference}/status")
    public ResponseEntity<SupportTicketResponse> updateStatus(@PathVariable String ticketReference,
                                                              @Valid @RequestBody TicketStatusUpdateRequest request,
                                                              HttpServletRequest httpRequest) {
        return ResponseEntity.ok(supportTicketService.updateStatus(ticketReference, request,
                identityResolver.requireIdentity(httpRequest)));
    }

    /** Support-only assignment / release. */
    @PostMapping("/tickets/{ticketReference}/assign")
    public ResponseEntity<SupportTicketResponse> assign(@PathVariable String ticketReference,
                                                        @Valid @RequestBody TicketAssignmentRequest request,
                                                        HttpServletRequest httpRequest) {
        return ResponseEntity.ok(supportTicketService.assignTicket(ticketReference, request,
                identityResolver.requireIdentity(httpRequest)));
    }
}
