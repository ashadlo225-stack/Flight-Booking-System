package com.flight.notification.service;

import com.flight.notification.dto.*;
import com.flight.notification.entity.*;
import com.flight.notification.exception.BadRequestException;
import com.flight.notification.exception.ForbiddenException;
import com.flight.notification.exception.InvalidTicketStateException;
import com.flight.notification.exception.ResourceNotFoundException;
import com.flight.notification.repository.SupportTicketMessageRepository;
import com.flight.notification.repository.SupportTicketRepository;
import com.flight.notification.security.RequestIdentity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SupportTicketServiceImplTest {

    private static final long CUSTOMER_ID = 42L;
    private static final long AGENT_ID = 7L;

    @Mock
    private SupportTicketRepository ticketRepository;

    @Mock
    private SupportTicketMessageRepository messageRepository;

    @Mock
    private TicketNotificationDispatcher notificationDispatcher;

    @InjectMocks
    private SupportTicketServiceImpl service;

    private RequestIdentity customer;
    private RequestIdentity agent;

    @BeforeEach
    void setUp() {
        customer = new RequestIdentity(CUSTOMER_ID, "priya@skywings.com", "Priya Raman", "ROLE_CUSTOMER");
        agent = new RequestIdentity(AGENT_ID, "agent@skywings.com", "Agent Ravi", "ROLE_SUPPORT");
        lenient().when(ticketRepository.save(any(SupportTicket.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private SupportTicket ticket(long id, TicketStatus status, long userId) {
        SupportTicket ticket = new SupportTicket();
        ticket.setId(id);
        ticket.setTicketReference("SKY-SUP-1" + id);
        ticket.setUserId(userId);
        ticket.setCustomerName("Priya Raman");
        ticket.setCustomerEmail("priya@skywings.com");
        ticket.setCategory(TicketCategory.PAYMENT);
        ticket.setPriority(TicketPriority.NORMAL);
        ticket.setSubject("Refund not received");
        ticket.setDescription("My refund for booking SKY-BK-1 has not arrived after 10 days.");
        ticket.setStatus(status);
        ticket.setCreatedAt(LocalDateTime.now().minusDays(1));
        return ticket;
    }

    private CreateTicketRequest createRequest(String category, String priority) {
        CreateTicketRequest request = new CreateTicketRequest();
        request.setSubject("Refund not received");
        request.setCategory(category);
        request.setPriority(priority);
        request.setDescription("My refund for booking SKY-BK-1 has not arrived after 10 days.");
        request.setBookingReference("SKY-BK-1");
        return request;
    }

    // ------------------------------------------------------------ create

    @Test
    @DisplayName("createTicket - persists an OPEN ticket owned by the authenticated customer")
    void createTicket_success() {
        when(ticketRepository.existsByTicketReference(anyString())).thenReturn(false);
        when(ticketRepository.findByUserIdAndSubjectIgnoreCaseAndStatusIn(eq(CUSTOMER_ID), anyString(), anyList()))
                .thenReturn(Collections.emptyList());

        SupportTicketResponse response = service.createTicket(createRequest("PAYMENT", "HIGH"), customer);

        assertNotNull(response);
        assertEquals(TicketStatus.OPEN.name(), response.getStatus());
        assertEquals("PAYMENT", response.getCategory());
        assertEquals("HIGH", response.getPriority());
        assertEquals(CUSTOMER_ID, response.getCustomerId());
        assertEquals("Priya Raman", response.getCustomerName());
        assertTrue(response.getTicketReference().startsWith("SKY-SUP-"));
        assertTrue(response.isCanReply());

        ArgumentCaptor<SupportTicket> ticketCaptor = ArgumentCaptor.forClass(SupportTicket.class);
        verify(ticketRepository).save(ticketCaptor.capture());
        assertEquals(CUSTOMER_ID, ticketCaptor.getValue().getUserId());
        assertEquals(TicketStatus.OPEN, ticketCaptor.getValue().getStatus());
        assertEquals("SKY-BK-1", ticketCaptor.getValue().getBookingReference());

        ArgumentCaptor<SupportTicketMessage> messageCaptor = ArgumentCaptor.forClass(SupportTicketMessage.class);
        verify(messageRepository).save(messageCaptor.capture());
        assertEquals(TicketAuthorRole.CUSTOMER, messageCaptor.getValue().getAuthorRole());
        assertFalse(messageCaptor.getValue().isInternalNote());

        verify(notificationDispatcher).dispatch(eq(CUSTOMER_ID), eq("priya@skywings.com"), contains("SKY-SUP-"), anyString());
    }

    @Test
    @DisplayName("createTicket - rejects an identical open ticket (duplicate submission guard)")
    void createTicket_duplicateRejected() {
        when(ticketRepository.findByUserIdAndSubjectIgnoreCaseAndStatusIn(eq(CUSTOMER_ID), anyString(), anyList()))
                .thenReturn(Collections.singletonList(ticket(1L, TicketStatus.OPEN, CUSTOMER_ID)));

        InvalidTicketStateException ex = assertThrows(InvalidTicketStateException.class,
                () -> service.createTicket(createRequest("PAYMENT", "HIGH"), customer));
        assertTrue(ex.getMessage().contains("SKY-SUP-11"));
        verify(ticketRepository, never()).save(any(SupportTicket.class));
    }

    @Test
    @DisplayName("createTicket - rejects an unknown category with HTTP 400 semantics")
    void createTicket_unknownCategory() {
        assertThrows(BadRequestException.class, () -> service.createTicket(createRequest("NOT_A_CATEGORY", "HIGH"), customer));
        verify(ticketRepository, never()).save(any(SupportTicket.class));
    }

    @Test
    @DisplayName("createTicket - an unknown priority falls back to validation error")
    void createTicket_unknownPriority() {
        assertThrows(BadRequestException.class, () -> service.createTicket(createRequest("PAYMENT", "WHENEVER"), customer));
    }

    // ------------------------------------------------------------ ownership

    @Test
    @DisplayName("getTicket - another customer's ticket is not readable")
    void getTicket_foreignTicketForbidden() {
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket(1L, TicketStatus.OPEN, 999L)));

        assertThrows(ForbiddenException.class, () -> service.getTicket("SKY-SUP-11", customer));
    }

    @Test
    @DisplayName("getTicket - unknown reference returns 404 semantics")
    void getTicket_notFound() {
        when(ticketRepository.findByTicketReference("SKY-SUP-999")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.getTicket("SKY-SUP-999", customer));
    }

    @Test
    @DisplayName("getTicket - internal notes are stripped from the customer view")
    void getTicket_hidesInternalNotesFromCustomer() {
        SupportTicket ticket = ticket(1L, TicketStatus.IN_PROGRESS, CUSTOMER_ID);
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket));
        when(messageRepository.findByTicketIdOrderByCreatedAtAscIdAsc(1L)).thenReturn(Arrays.asList(
                new SupportTicketMessage(ticket, CUSTOMER_ID, "Priya Raman", TicketAuthorRole.CUSTOMER, "where is my refund", false),
                new SupportTicketMessage(ticket, AGENT_ID, "Agent Ravi", TicketAuthorRole.SUPPORT, "public reply", false),
                new SupportTicketMessage(ticket, AGENT_ID, "Agent Ravi", TicketAuthorRole.SUPPORT, "INTERNAL: escalate to finance", true)));

        SupportTicketResponse response = service.getTicket("SKY-SUP-11", customer);

        assertEquals(2, response.getMessages().size());
        assertTrue(response.getMessages().stream().noneMatch(m -> m.getBody().contains("INTERNAL")));
        assertTrue(response.getAllowedTransitions().isEmpty());
    }

    @Test
    @DisplayName("getTicket - support agents see internal notes and allowed transitions")
    void getTicket_agentSeesEverything() {
        SupportTicket ticket = ticket(1L, TicketStatus.AWAITING_CUSTOMER, CUSTOMER_ID);
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket));
        when(messageRepository.findByTicketIdOrderByCreatedAtAscIdAsc(1L)).thenReturn(Collections.singletonList(
                new SupportTicketMessage(ticket, AGENT_ID, "Agent Ravi", TicketAuthorRole.SUPPORT, "INTERNAL note", true)));

        SupportTicketResponse response = service.getTicket("SKY-SUP-11", agent);

        assertEquals(1, response.getMessages().size());
        assertTrue(response.getMessages().get(0).isInternalNote());
        assertTrue(response.getAllowedTransitions().containsAll(Arrays.asList("IN_PROGRESS", "RESOLVED", "CLOSED")));
    }

    // ------------------------------------------------------------ replies

    @Test
    @DisplayName("reply - customer reply on AWAITING_CUSTOMER returns the ticket to the queue")
    void reply_customerReturnsTicketToQueue() {
        SupportTicket ticket = ticket(1L, TicketStatus.AWAITING_CUSTOMER, CUSTOMER_ID);
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket));
        when(messageRepository.findByTicketIdOrderByCreatedAtAscIdAsc(1L)).thenReturn(Collections.emptyList());

        SupportTicketResponse response = service.reply("SKY-SUP-11", replyRequest("Here is the bank reference: 4567"), customer);

        assertEquals(TicketStatus.IN_PROGRESS.name(), response.getStatus());
        assertEquals(0, response.getReopenCount());
    }

    @Test
    @DisplayName("reply - customer reply on RESOLVED reopens the ticket")
    void reply_customerReopensResolvedTicket() {
        SupportTicket ticket = ticket(1L, TicketStatus.RESOLVED, CUSTOMER_ID);
        ticket.setResolvedAt(LocalDateTime.now().minusHours(2));
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket));
        when(messageRepository.findByTicketIdOrderByCreatedAtAscIdAsc(1L)).thenReturn(Collections.emptyList());

        SupportTicketResponse response = service.reply("SKY-SUP-11", replyRequest("The refund still has not arrived."), customer);

        assertEquals(TicketStatus.IN_PROGRESS.name(), response.getStatus());
        assertEquals(1, response.getReopenCount());
        assertNull(response.getResolvedAt());
    }

    @Test
    @DisplayName("reply - closed tickets reject further customer messages")
    void reply_closedTicketRejected() {
        SupportTicket ticket = ticket(1L, TicketStatus.CLOSED, CUSTOMER_ID);
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket));

        assertThrows(InvalidTicketStateException.class,
                () -> service.reply("SKY-SUP-11", replyRequest("Please help again"), customer));
        verify(messageRepository, never()).save(any(SupportTicketMessage.class));
    }

    @Test
    @DisplayName("reply - customers cannot create internal notes")
    void reply_customerCannotAddInternalNote() {
        SupportTicket ticket = ticket(1L, TicketStatus.OPEN, CUSTOMER_ID);
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket));

        TicketReplyRequest request = replyRequest("sneaky internal note");
        request.setInternalNote(true);

        assertThrows(ForbiddenException.class, () -> service.reply("SKY-SUP-11", request, customer));
        verify(messageRepository, never()).save(any(SupportTicketMessage.class));
    }

    @Test
    @DisplayName("reply - agent reply on an OPEN ticket moves it to IN_PROGRESS and notifies the customer")
    void reply_agentMovesOpenTicketToInProgress() {
        SupportTicket ticket = ticket(1L, TicketStatus.OPEN, CUSTOMER_ID);
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket));
        when(messageRepository.findByTicketIdOrderByCreatedAtAscIdAsc(1L)).thenReturn(Collections.emptyList());

        SupportTicketResponse response = service.reply("SKY-SUP-11", replyRequest("We are checking with the bank."), agent);

        assertEquals(TicketStatus.IN_PROGRESS.name(), response.getStatus());
        verify(ticketRepository, atLeastOnce()).save(any(SupportTicket.class));
        verify(notificationDispatcher).dispatch(eq(CUSTOMER_ID), anyString(), contains("New reply"), anyString());
    }

    @Test
    @DisplayName("reply - an internal note is stored but never notified to the customer")
    void reply_internalNoteDoesNotNotifyCustomer() {
        SupportTicket ticket = ticket(1L, TicketStatus.IN_PROGRESS, CUSTOMER_ID);
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket));
        when(messageRepository.findByTicketIdOrderByCreatedAtAscIdAsc(1L)).thenReturn(Collections.emptyList());

        TicketReplyRequest request = replyRequest("Internal: refund queue is stuck, escalate to finance.");
        request.setInternalNote(true);

        SupportTicketResponse response = service.reply("SKY-SUP-11", request, agent);

        ArgumentCaptor<SupportTicketMessage> captor = ArgumentCaptor.forClass(SupportTicketMessage.class);
        verify(messageRepository).save(captor.capture());
        assertTrue(captor.getValue().isInternalNote());
        assertEquals(TicketAuthorRole.SUPPORT, captor.getValue().getAuthorRole());
        verify(notificationDispatcher, never()).dispatch(any(), anyString(), anyString(), anyString());
        assertEquals(TicketStatus.IN_PROGRESS.name(), response.getStatus());
    }

    // ------------------------------------------------------------ status lifecycle

    @Test
    @DisplayName("updateStatus - valid transition is persisted with a resolved timestamp")
    void updateStatus_validTransition() {
        SupportTicket ticket = ticket(1L, TicketStatus.IN_PROGRESS, CUSTOMER_ID);
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket));
        when(messageRepository.findByTicketIdOrderByCreatedAtAscIdAsc(1L)).thenReturn(Collections.emptyList());

        SupportTicketResponse response = service.updateStatus("SKY-SUP-11", statusRequest("RESOLVED", "Refund credited."), agent);

        assertEquals(TicketStatus.RESOLVED.name(), response.getStatus());
        assertNotNull(response.getResolvedAt());
        assertEquals(AGENT_ID, response.getAssignedAgentId());
        verify(notificationDispatcher).dispatch(eq(CUSTOMER_ID), anyString(), contains("is now RESOLVED"), anyString());
    }

    @Test
    @DisplayName("updateStatus - invalid transition (RESOLVED -> AWAITING_CUSTOMER) is rejected")
    void updateStatus_invalidTransitionRejected() {
        SupportTicket ticket = ticket(1L, TicketStatus.RESOLVED, CUSTOMER_ID);
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket));

        InvalidTicketStateException ex = assertThrows(InvalidTicketStateException.class,
                () -> service.updateStatus("SKY-SUP-11", statusRequest("AWAITING_CUSTOMER", null), agent));
        assertTrue(ex.getMessage().contains("Allowed transitions"));
        verify(ticketRepository, never()).save(any(SupportTicket.class));
    }

    @Test
    @DisplayName("updateStatus - a closed ticket cannot be resolved again")
    void updateStatus_closedCannotBecomeResolved() {
        SupportTicket ticket = ticket(1L, TicketStatus.CLOSED, CUSTOMER_ID);
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket));

        assertThrows(InvalidTicketStateException.class,
                () -> service.updateStatus("SKY-SUP-11", statusRequest("RESOLVED", null), agent));
    }

    @Test
    @DisplayName("updateStatus - customers cannot change status")
    void updateStatus_customerForbidden() {
        assertThrows(ForbiddenException.class,
                () -> service.updateStatus("SKY-SUP-11", statusRequest("RESOLVED", null), customer));
        verify(ticketRepository, never()).findByTicketReference(anyString());
    }

    @Test
    @DisplayName("updateStatus - unknown status value is rejected")
    void updateStatus_unknownStatus() {
        SupportTicket ticket = ticket(1L, TicketStatus.OPEN, CUSTOMER_ID);
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket));

        assertThrows(BadRequestException.class,
                () -> service.updateStatus("SKY-SUP-11", statusRequest("DONE", null), agent));
    }

    @Test
    @DisplayName("updateStatus - reopening from RESOLVED counts as a reopen")
    void updateStatus_reopenFromResolvedCountsReopen() {
        SupportTicket ticket = ticket(1L, TicketStatus.RESOLVED, CUSTOMER_ID);
        ticket.setResolvedAt(LocalDateTime.now());
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket));
        when(messageRepository.findByTicketIdOrderByCreatedAtAscIdAsc(1L)).thenReturn(Collections.emptyList());

        SupportTicketResponse response = service.updateStatus("SKY-SUP-11", statusRequest("IN_PROGRESS", "Customer replied by phone."), agent);

        assertEquals(TicketStatus.IN_PROGRESS.name(), response.getStatus());
        assertEquals(1, response.getReopenCount());
        assertNull(response.getResolvedAt());
    }

    // ------------------------------------------------------------ reopen

    @Test
    @DisplayName("reopenTicket - only resolved/closed tickets can be reopened")
    void reopenTicket_requiresReopenableStatus() {
        SupportTicket ticket = ticket(1L, TicketStatus.OPEN, CUSTOMER_ID);
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket));

        assertThrows(InvalidTicketStateException.class, () -> service.reopenTicket("SKY-SUP-11", customer));
    }

    @Test
    @DisplayName("reopenTicket - reopen budget is enforced")
    void reopenTicket_budgetExceeded() {
        SupportTicket ticket = ticket(1L, TicketStatus.CLOSED, CUSTOMER_ID);
        ticket.setReopenCount(3);
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket));

        InvalidTicketStateException ex = assertThrows(InvalidTicketStateException.class,
                () -> service.reopenTicket("SKY-SUP-11", customer));
        assertTrue(ex.getMessage().contains("already been reopened"));
    }

    @Test
    @DisplayName("reopenTicket - moves a closed ticket back to IN_PROGRESS")
    void reopenTicket_success() {
        SupportTicket ticket = ticket(1L, TicketStatus.CLOSED, CUSTOMER_ID);
        ticket.setClosedAt(LocalDateTime.now().minusDays(1));
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket));
        when(messageRepository.findByTicketIdOrderByCreatedAtAscIdAsc(1L)).thenReturn(Collections.emptyList());

        SupportTicketResponse response = service.reopenTicket("SKY-SUP-11", customer);

        assertEquals(TicketStatus.IN_PROGRESS.name(), response.getStatus());
        assertEquals(1, response.getReopenCount());
        assertNull(response.getClosedAt());
        // Back in progress, so it is not directly reopenable again.
        assertFalse(response.isCanReopen());
        assertTrue(response.isCanReply());
    }

    // ------------------------------------------------------------ support console

    @Test
    @DisplayName("listTicketsForSupport - requires the support/admin role")
    void listTicketsForSupport_customerForbidden() {
        assertThrows(ForbiddenException.class, () -> service.listTicketsForSupport(
                null, null, null, null, "ALL", "NEWEST", 0, 10, customer));
    }

    @Test
    @DisplayName("listTicketsForSupport - passes filters, paging and MINE assignment to the repository")
    void listTicketsForSupport_filtersAndPaging() {
        SupportTicket ticket = ticket(1L, TicketStatus.OPEN, CUSTOMER_ID);
        Page<SupportTicket> page = new PageImpl<>(Collections.singletonList(ticket),
                org.springframework.data.domain.PageRequest.of(1, 5), 6);
        when(ticketRepository.searchForSupport(eq("%refund%"), eq("OPEN"), eq("HIGH"), eq("*"), eq(AGENT_ID),
                eq(false), any(Pageable.class))).thenReturn(page);
        when(messageRepository.countPublicMessagesByTicketIds(anyList()))
                .thenReturn(Collections.singletonList(new Object[]{1L, 4L}));

        TicketPageResponse response = service.listTicketsForSupport("refund", "open", "high", null,
                "mine", "priority", 1, 5, agent);

        assertEquals(1, response.getContent().size());
        assertEquals(4L, response.getContent().get(0).getMessageCount());
        assertEquals(1, response.getPage());
        assertEquals(5, response.getSize());

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(ticketRepository).searchForSupport(anyString(), anyString(), anyString(), anyString(), anyLong(),
                anyBoolean(), pageableCaptor.capture());
        assertEquals(1, pageableCaptor.getValue().getPageNumber());
        assertEquals(5, pageableCaptor.getValue().getPageSize());
        assertEquals("priorityRank: DESC,createdAt: DESC", pageableCaptor.getValue().getSort().toString());
    }

    @Test
    @DisplayName("listTicketsForSupport - UNASSIGNED filter releases the agent constraint")
    void listTicketsForSupport_unassignedFilter() {
        when(ticketRepository.searchForSupport(anyString(), anyString(), anyString(), anyString(), eq(0L),
                eq(true), any(Pageable.class))).thenReturn(new PageImpl<>(new ArrayList<>()));

        TicketPageResponse response = service.listTicketsForSupport("", "*", "*", "*", "unassigned", "oldest", 0, 10, agent);

        assertTrue(response.getContent().isEmpty());
        assertEquals(0, response.getTotalElements());
    }

    @Test
    @DisplayName("getDashboard - counts come from the grouped repository query")
    void getDashboard_counts() {
        List<Object[]> rows = Arrays.asList(
                new Object[]{TicketStatus.OPEN, 3L},
                new Object[]{TicketStatus.IN_PROGRESS, 2L},
                new Object[]{TicketStatus.AWAITING_CUSTOMER, 1L},
                new Object[]{TicketStatus.RESOLVED, 4L},
                new Object[]{TicketStatus.CLOSED, 5L});
        when(ticketRepository.countGroupedByStatus()).thenReturn(rows);
        when(ticketRepository.countByAssignedAgentIdIsNull()).thenReturn(6L);
        when(ticketRepository.countByAssignedAgentId(AGENT_ID)).thenReturn(2L);

        TicketDashboardResponse dashboard = service.getDashboard(agent);

        assertEquals(15, dashboard.getTotal());
        assertEquals(3, dashboard.getOpen());
        assertEquals(2, dashboard.getInProgress());
        assertEquals(1, dashboard.getAwaitingCustomer());
        assertEquals(4, dashboard.getResolved());
        assertEquals(5, dashboard.getClosed());
        assertEquals(6, dashboard.getUnassigned());
        assertEquals(2, dashboard.getAssignedToMe());
    }

    @Test
    @DisplayName("assignTicket - self assignment records the acting agent")
    void assignTicket_selfAssign() {
        SupportTicket ticket = ticket(1L, TicketStatus.IN_PROGRESS, CUSTOMER_ID);
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket));
        when(messageRepository.findByTicketIdOrderByCreatedAtAscIdAsc(1L)).thenReturn(Collections.emptyList());

        TicketAssignmentRequest request = new TicketAssignmentRequest();
        SupportTicketResponse response = service.assignTicket("SKY-SUP-11", request, agent);

        assertEquals(AGENT_ID, response.getAssignedAgentId());
        assertEquals("Agent Ravi", response.getAssignedAgentName());
        verify(notificationDispatcher).dispatch(eq(CUSTOMER_ID), anyString(), contains("assignment"), anyString());
    }

    @Test
    @DisplayName("assignTicket - release clears the assignment")
    void assignTicket_release() {
        SupportTicket ticket = ticket(1L, TicketStatus.IN_PROGRESS, CUSTOMER_ID);
        ticket.setAssignedAgentId(AGENT_ID);
        ticket.setAssignedAgentName("Agent Ravi");
        when(ticketRepository.findByTicketReference("SKY-SUP-11")).thenReturn(Optional.of(ticket));
        when(messageRepository.findByTicketIdOrderByCreatedAtAscIdAsc(1L)).thenReturn(Collections.emptyList());

        TicketAssignmentRequest request = new TicketAssignmentRequest();
        request.setUnassign(true);

        SupportTicketResponse response = service.assignTicket("SKY-SUP-11", request, agent);

        assertNull(response.getAssignedAgentId());
        assertNull(response.getAssignedAgentName());
    }

    @Test
    @DisplayName("assignTicket - customers cannot assign tickets")
    void assignTicket_customerForbidden() {
        assertThrows(ForbiddenException.class, () -> service.assignTicket("SKY-SUP-11", new TicketAssignmentRequest(), customer));
    }

    @Test
    @DisplayName("getMyTickets - only the caller's tickets are queried")
    void getMyTickets_scopedToCaller() {
        SupportTicket mine = ticket(1L, TicketStatus.OPEN, CUSTOMER_ID);
        when(ticketRepository.findByUserIdOrderByCreatedAtDesc(CUSTOMER_ID)).thenReturn(Collections.singletonList(mine));
        when(messageRepository.countPublicMessagesByTicketIds(anyList()))
                .thenReturn(Collections.singletonList(new Object[]{1L, 2L}));

        List<SupportTicketResponse> tickets = service.getMyTickets(customer);

        assertEquals(1, tickets.size());
        assertEquals(2L, tickets.get(0).getMessageCount());
        verify(ticketRepository).findByUserIdOrderByCreatedAtDesc(CUSTOMER_ID);
    }

    private TicketReplyRequest replyRequest(String message) {
        TicketReplyRequest request = new TicketReplyRequest();
        request.setMessage(message);
        return request;
    }

    private TicketStatusUpdateRequest statusRequest(String status, String note) {
        TicketStatusUpdateRequest request = new TicketStatusUpdateRequest();
        request.setStatus(status);
        request.setNote(note);
        return request;
    }
}
