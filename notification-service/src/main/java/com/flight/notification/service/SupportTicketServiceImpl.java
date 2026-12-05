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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional
public class SupportTicketServiceImpl implements SupportTicketService {

    private static final Logger logger = LoggerFactory.getLogger(SupportTicketServiceImpl.class);

    /** Statuses that count as "already being handled" for the duplicate-submission guard. */
    private static final List<TicketStatus> ACTIVE_STATUSES =
            Arrays.asList(TicketStatus.OPEN, TicketStatus.IN_PROGRESS, TicketStatus.AWAITING_CUSTOMER);

    private static final int MAX_REOPENS = 3;
    private static final int MAX_PAGE_SIZE = 50;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final SupportTicketRepository ticketRepository;
    private final SupportTicketMessageRepository messageRepository;
    private final TicketNotificationDispatcher notificationDispatcher;

    public SupportTicketServiceImpl(SupportTicketRepository ticketRepository,
                                    SupportTicketMessageRepository messageRepository,
                                    TicketNotificationDispatcher notificationDispatcher) {
        this.ticketRepository = ticketRepository;
        this.messageRepository = messageRepository;
        this.notificationDispatcher = notificationDispatcher;
    }

    // ------------------------------------------------------------------ customer side

    @Override
    public SupportTicketResponse createTicket(CreateTicketRequest request, RequestIdentity identity) {
        requireAuthenticated(identity);

        TicketCategory category = parseCategory(request.getCategory());
        TicketPriority priority = parsePriority(request.getPriority());
        String subject = request.getSubject().trim();
        String description = request.getDescription().trim();
        String bookingReference = trimToNull(request.getBookingReference());

        // Duplicate-submission guard: the same customer re-sending an identical subject while
        // an earlier ticket is still open.
        List<SupportTicket> duplicates = ticketRepository
                .findByUserIdAndSubjectIgnoreCaseAndStatusIn(identity.userId(), subject, ACTIVE_STATUSES);
        Optional<SupportTicket> duplicate = duplicates.stream()
                .filter(existing -> existing.getDescription() != null
                        && existing.getDescription().trim().equalsIgnoreCase(description))
                .findFirst();
        if (duplicate.isPresent()) {
            throw new InvalidTicketStateException("An identical ticket is already open with reference "
                    + duplicate.get().getTicketReference() + ". Please reply on that ticket instead.");
        }

        SupportTicket ticket = new SupportTicket();
        ticket.setTicketReference(generateReference());
        ticket.setUserId(identity.userId());
        ticket.setCustomerName(identity.displayName());
        ticket.setCustomerEmail(resolveEmail(identity));
        ticket.setCategory(category);
        ticket.setPriority(priority);
        ticket.setSubject(subject);
        ticket.setDescription(description);
        ticket.setBookingReference(bookingReference);
        ticket.setStatus(TicketStatus.OPEN);

        SupportTicket saved = ticketRepository.save(ticket);
        messageRepository.save(new SupportTicketMessage(saved, identity.userId(), identity.displayName(),
                TicketAuthorRole.CUSTOMER, description, false));

        logger.info("Support ticket {} created by user {} ({} / {})",
                saved.getTicketReference(), identity.userId(), category, priority);

        notificationDispatcher.dispatch(
                saved.getUserId(),
                saved.getCustomerEmail(),
                "Support ticket " + saved.getTicketReference() + " received - SkyWings",
                "<p>Hello " + escape(saved.getCustomerName()) + ",</p>"
                        + "<p>We have logged your support request <strong>" + saved.getTicketReference() + "</strong>.</p>"
                        + "<p><strong>Category:</strong> " + saved.getCategory()
                        + "<br/><strong>Priority:</strong> " + saved.getPriority()
                        + "<br/><strong>Subject:</strong> " + escape(saved.getSubject()) + "</p>"
                        + "<p>Our 24x7 support desk will review your query and reply on the ticket.</p>");

        return toDetail(saved, identity);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SupportTicketResponse> getMyTickets(RequestIdentity identity) {
        requireAuthenticated(identity);
        List<SupportTicket> tickets = ticketRepository.findByUserIdOrderByCreatedAtDesc(identity.userId());
        Map<Long, Long> messageCounts = countPublicMessages(tickets.stream().map(SupportTicket::getId).collect(Collectors.toList()));
        return tickets.stream()
                .map(ticket -> decorate(ticket, identity, messageCounts.getOrDefault(ticket.getId(), 0L)))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public SupportTicketResponse getTicket(String ticketReference, RequestIdentity identity) {
        requireAuthenticated(identity);
        SupportTicket ticket = findTicket(ticketReference);
        assertCanRead(ticket, identity);
        return toDetail(ticket, identity);
    }

    @Override
    public SupportTicketResponse reply(String ticketReference, TicketReplyRequest request, RequestIdentity identity) {
        requireAuthenticated(identity);
        SupportTicket ticket = findTicket(ticketReference);
        assertCanRead(ticket, identity);

        boolean agent = identity.isTicketAgent();
        String body = request.getMessage().trim();

        if (!agent && request.isInternalNoteRequested()) {
            throw new ForbiddenException("Only support agents can add internal notes.");
        }
        if (!ticket.getStatus().acceptsMessages()) {
            throw new InvalidTicketStateException("Ticket " + ticket.getTicketReference()
                    + " is closed. Reopen it before sending another message.");
        }

        TicketStatus previous = ticket.getStatus();
        if (agent) {
            messageRepository.save(new SupportTicketMessage(ticket, identity.userId(), identity.displayName(),
                    TicketAuthorRole.SUPPORT, body, request.isInternalNoteRequested()));
            if (previous == TicketStatus.OPEN) {
                applyStatus(ticket, TicketStatus.IN_PROGRESS);
                addSystemMessage(ticket, "Ticket picked up by " + identity.displayName() + ".");
            }
        } else {
            messageRepository.save(new SupportTicketMessage(ticket, identity.userId(), identity.displayName(),
                    TicketAuthorRole.CUSTOMER, body, false));
            // A customer reply puts the ticket back in the agent queue.
            if (previous == TicketStatus.RESOLVED) {
                reopen(ticket, identity, "Reopened by the customer.");
            } else if (previous == TicketStatus.AWAITING_CUSTOMER) {
                applyStatus(ticket, TicketStatus.IN_PROGRESS);
                addSystemMessage(ticket, "Customer replied; ticket returned to the support queue.");
            }
        }

        ticket.setUpdatedAt(LocalDateTime.now());
        SupportTicket saved = ticketRepository.save(ticket);

        // Internal notes stay private: no customer notification is sent for them.
        if (!request.isInternalNoteRequested()) {
            notificationDispatcher.dispatch(
                    saved.getUserId(),
                    saved.getCustomerEmail(),
                    "New reply on support ticket " + saved.getTicketReference(),
                    "<p>Hello " + escape(saved.getCustomerName()) + ",</p>"
                            + "<p>A new message was added to your support ticket <strong>"
                            + saved.getTicketReference() + "</strong>"
                            + " (status: " + saved.getStatus() + ").</p>"
                            + "<blockquote>" + escape(body).replace("\n", "<br/>") + "</blockquote>"
                            + "<p>Open SkyWings &rarr; Customer Support to reply.</p>");
        }

        return toDetail(saved, identity);
    }

    @Override
    public SupportTicketResponse reopenTicket(String ticketReference, RequestIdentity identity) {
        requireAuthenticated(identity);
        SupportTicket ticket = findTicket(ticketReference);
        assertCanRead(ticket, identity);

        if (!ticket.getStatus().isReopenable()) {
            throw new InvalidTicketStateException("Ticket " + ticket.getTicketReference()
                    + " is " + ticket.getStatus() + " and cannot be reopened.");
        }
        reopen(ticket, identity, "Reopened by " + identity.displayName() + ".");
        SupportTicket saved = ticketRepository.save(ticket);

        notificationDispatcher.dispatch(
                saved.getUserId(),
                saved.getCustomerEmail(),
                "Support ticket " + saved.getTicketReference() + " reopened",
                "<p>Ticket <strong>" + saved.getTicketReference() + "</strong> was reopened and is back with the support desk.</p>");

        return toDetail(saved, identity);
    }

    // ------------------------------------------------------------------ support side

    @Override
    @Transactional(readOnly = true)
    public TicketPageResponse listTicketsForSupport(String search, String status, String priority, String category,
                                                    String assignment, String sort, int page, int size,
                                                    RequestIdentity identity) {
        requireAgent(identity);

        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int safePage = Math.max(page, 0);
        String pattern = likePattern(search);
        String statusFilter = statusFilterValue(status);
        String priorityFilter = filterValue(priority, TicketPriority.class);
        String categoryFilter = filterValue(category, TicketCategory.class);

        Long agentId = 0L;
        boolean unassignedOnly = false;
        String assignmentMode = assignment == null ? "ALL" : assignment.trim().toUpperCase(Locale.ROOT);
        if ("MINE".equals(assignmentMode)) {
            agentId = identity.userId();
        } else if ("UNASSIGNED".equals(assignmentMode)) {
            unassignedOnly = true;
        }

        Pageable pageable = PageRequest.of(safePage, safeSize, sortFor(sort));
        Page<SupportTicket> result = ticketRepository.searchForSupport(pattern, statusFilter, priorityFilter,
                categoryFilter, agentId, unassignedOnly, pageable);

        Map<Long, Long> counts = countPublicMessages(
                result.getContent().stream().map(SupportTicket::getId).collect(Collectors.toList()));

        List<SupportTicketResponse> content = result.getContent().stream()
                .map(ticket -> decorate(ticket, identity, counts.getOrDefault(ticket.getId(), 0L)))
                .collect(Collectors.toList());

        return new TicketPageResponse(content, result.getNumber(), result.getSize(), result.getTotalElements(),
                result.getTotalPages(), result.isFirst(), result.isLast());
    }

    @Override
    public SupportTicketResponse updateStatus(String ticketReference, TicketStatusUpdateRequest request,
                                              RequestIdentity identity) {
        requireAgent(identity);
        SupportTicket ticket = findTicket(ticketReference);
        TicketStatus target = parseStatus(request.getStatus());

        if (!ticket.getStatus().canTransitionTo(target)) {
            throw new InvalidTicketStateException("Cannot change ticket " + ticket.getTicketReference()
                    + " from " + ticket.getStatus() + " to " + target + ". Allowed transitions: "
                    + ticket.getStatus().allowedNextStatuses());
        }

        TicketStatus previous = ticket.getStatus();
        applyStatus(ticket, target);
        if (target == TicketStatus.IN_PROGRESS && previous.isReopenable()) {
            ticket.setReopenCount(ticket.getReopenCount() + 1);
        }
        if (ticket.getAssignedAgentId() == null) {
            ticket.setAssignedAgentId(identity.userId());
            ticket.setAssignedAgentName(identity.displayName());
        }
        if (request.getNote() != null && !request.getNote().trim().isEmpty()) {
            messageRepository.save(new SupportTicketMessage(ticket, identity.userId(), identity.displayName(),
                    TicketAuthorRole.SUPPORT, request.getNote().trim(), false));
        }
        addSystemMessage(ticket, "Status changed from " + previous + " to " + target
                + " by " + identity.displayName() + ".");
        ticket.setUpdatedAt(LocalDateTime.now());
        SupportTicket saved = ticketRepository.save(ticket);

        logger.info("Ticket {} moved {} -> {} by user {}",
                saved.getTicketReference(), previous, target, identity.userId());

        notificationDispatcher.dispatch(
                saved.getUserId(),
                saved.getCustomerEmail(),
                "Support ticket " + saved.getTicketReference() + " is now " + target,
                "<p>Hello " + escape(saved.getCustomerName()) + ",</p>"
                        + "<p>Your support ticket <strong>" + saved.getTicketReference()
                        + "</strong> changed status from " + previous + " to <strong>" + target + "</strong>.</p>");

        return toDetail(saved, identity);
    }

    @Override
    public SupportTicketResponse assignTicket(String ticketReference, TicketAssignmentRequest request,
                                              RequestIdentity identity) {
        requireAgent(identity);
        SupportTicket ticket = findTicket(ticketReference);

        if (request.isUnassignRequested()) {
            ticket.setAssignedAgentId(null);
            ticket.setAssignedAgentName(null);
            addSystemMessage(ticket, "Ticket released to the unassigned queue by " + identity.displayName() + ".");
        } else {
            Long agentId = request.getAgentId() != null ? request.getAgentId() : identity.userId();
            String agentName = trimToNull(request.getAgentName());
            if (agentName == null) {
                agentName = agentId.equals(identity.userId()) ? identity.displayName() : "Agent #" + agentId;
            }
            ticket.setAssignedAgentId(agentId);
            ticket.setAssignedAgentName(agentName);
            addSystemMessage(ticket, "Assigned to " + agentName + " by " + identity.displayName() + ".");
        }
        ticket.setUpdatedAt(LocalDateTime.now());
        SupportTicket saved = ticketRepository.save(ticket);

        notificationDispatcher.dispatch(
                saved.getUserId(),
                saved.getCustomerEmail(),
                "Support ticket " + saved.getTicketReference() + " assignment updated",
                "<p>Your ticket <strong>" + saved.getTicketReference() + "</strong> is being handled by "
                        + escape(saved.getAssignedAgentName() != null ? saved.getAssignedAgentName() : "the support desk")
                        + ".</p>");

        return toDetail(saved, identity);
    }

    @Override
    @Transactional(readOnly = true)
    public TicketDashboardResponse getDashboard(RequestIdentity identity) {
        requireAgent(identity);

        TicketDashboardResponse dashboard = new TicketDashboardResponse();
        long total = 0;
        for (Object[] row : ticketRepository.countGroupedByStatus()) {
            TicketStatus status = (TicketStatus) row[0];
            long count = ((Number) row[1]).longValue();
            total += count;
            switch (status) {
                case OPEN:
                    dashboard.setOpen(count);
                    break;
                case IN_PROGRESS:
                    dashboard.setInProgress(count);
                    break;
                case AWAITING_CUSTOMER:
                    dashboard.setAwaitingCustomer(count);
                    break;
                case RESOLVED:
                    dashboard.setResolved(count);
                    break;
                case CLOSED:
                    dashboard.setClosed(count);
                    break;
                default:
                    break;
            }
        }
        dashboard.setTotal(total);
        dashboard.setUnassigned(ticketRepository.countByAssignedAgentIdIsNull());
        dashboard.setAssignedToMe(ticketRepository.countByAssignedAgentId(identity.userId()));
        return dashboard;
    }

    // ------------------------------------------------------------------ helpers

    private SupportTicket findTicket(String ticketReference) {
        if (ticketReference == null || ticketReference.trim().isEmpty()) {
            throw new BadRequestException("Ticket reference is required");
        }
        return ticketRepository.findByTicketReference(ticketReference.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Support ticket not found: " + ticketReference));
    }

    private void assertCanRead(SupportTicket ticket, RequestIdentity identity) {
        if (identity.isTicketAgent()) {
            return;
        }
        if (!Objects.equals(ticket.getUserId(), identity.userId())) {
            // Never reveal whether the other ticket exists.
            throw new ForbiddenException("You are not allowed to access ticket " + ticket.getTicketReference() + ".");
        }
    }

    private void requireAgent(RequestIdentity identity) {
        requireAuthenticated(identity);
        if (!identity.isTicketAgent()) {
            throw new ForbiddenException("Support ticket management requires the support or admin role.");
        }
    }

    /** Every ticket endpoint requires an authenticated principal; the resolver guarantees one. */
    private void requireAuthenticated(RequestIdentity identity) {
        if (identity == null || identity.userId() == null) {
            throw new ForbiddenException("An authenticated user is required.");
        }
    }

    /** Applies the status and keeps resolved/closed timestamps consistent. */
    private void applyStatus(SupportTicket ticket, TicketStatus target) {
        ticket.setStatus(target);
        if (target == TicketStatus.RESOLVED) {
            ticket.setResolvedAt(LocalDateTime.now());
        } else if (target == TicketStatus.CLOSED) {
            ticket.setClosedAt(LocalDateTime.now());
            if (ticket.getResolvedAt() == null) {
                ticket.setResolvedAt(LocalDateTime.now());
            }
        } else {
            ticket.setResolvedAt(null);
            ticket.setClosedAt(null);
        }
    }

    private void reopen(SupportTicket ticket, RequestIdentity identity, String reason) {
        if (ticket.getReopenCount() >= MAX_REOPENS) {
            throw new InvalidTicketStateException("Ticket " + ticket.getTicketReference()
                    + " has already been reopened " + ticket.getReopenCount()
                    + " times. Please raise a new ticket with full details.");
        }
        applyStatus(ticket, TicketStatus.IN_PROGRESS);
        ticket.setReopenCount(ticket.getReopenCount() + 1);
        addSystemMessage(ticket, reason);
    }

    private void addSystemMessage(SupportTicket ticket, String body) {
        messageRepository.save(new SupportTicketMessage(ticket, null, "SkyWings Support Desk",
                TicketAuthorRole.SYSTEM, body, false));
    }

    private SupportTicketResponse toDetail(SupportTicket ticket, RequestIdentity identity) {
        SupportTicketResponse dto = decorate(ticket, identity, messageRepository
                .countByTicketIdAndInternalNoteFalse(ticket.getId()));
        List<SupportTicketMessage> messages = messageRepository
                .findByTicketIdOrderByCreatedAtAscIdAsc(ticket.getId());
        boolean agent = identity.isTicketAgent();
        dto.setMessages(messages.stream()
                // Internal notes are filtered out for anyone who is not a support agent.
                .filter(message -> agent || !message.isInternalNote())
                .map(SupportTicketMessageResponse::from)
                .collect(Collectors.toList()));
        return dto;
    }

    private SupportTicketResponse decorate(SupportTicket ticket, RequestIdentity identity, long publicMessageCount) {
        SupportTicketResponse dto = SupportTicketResponse.from(ticket);
        dto.setMessageCount(publicMessageCount);
        dto.setCanReply(ticket.getStatus().acceptsMessages());
        dto.setCanReopen(ticket.getStatus().isReopenable() && ticket.getReopenCount() < MAX_REOPENS);
        if (identity.isTicketAgent()) {
            dto.setAllowedTransitions(ticket.getStatus().allowedNextStatuses().stream()
                    .map(Enum::name)
                    .sorted()
                    .collect(Collectors.toList()));
        }
        return dto;
    }

    private Map<Long, Long> countPublicMessages(List<Long> ticketIds) {
        List<Long> ids = ticketIds.stream().filter(Objects::nonNull).collect(Collectors.toList());
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : messageRepository.countPublicMessagesByTicketIds(ids)) {
            counts.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        return counts;
    }

    private String generateReference() {
        for (int attempt = 0; attempt < 12; attempt++) {
            String candidate = "SKY-SUP-" + (100000 + RANDOM.nextInt(900000));
            if (!ticketRepository.existsByTicketReference(candidate)) {
                return candidate;
            }
        }
        throw new InvalidTicketStateException("Could not allocate a ticket reference, please retry.");
    }

    private String resolveEmail(RequestIdentity identity) {
        if (identity.email() != null && !identity.email().trim().isEmpty()) {
            return identity.email().trim();
        }
        return "user" + identity.userId() + "@skywings.local";
    }

    private TicketCategory parseCategory(String raw) {
        try {
            return TicketCategory.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (Exception ex) {
            throw new BadRequestException("Unknown category '" + raw + "'. Allowed values: "
                    + Arrays.toString(TicketCategory.values()));
        }
    }

    private TicketPriority parsePriority(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return TicketPriority.NORMAL;
        }
        try {
            return TicketPriority.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (Exception ex) {
            throw new BadRequestException("Unknown priority '" + raw + "'. Allowed values: "
                    + Arrays.toString(TicketPriority.values()));
        }
    }

    private TicketStatus parseStatus(String raw) {
        try {
            return TicketStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (Exception ex) {
            throw new BadRequestException("Unknown status '" + raw + "'. Allowed values: "
                    + Arrays.toString(TicketStatus.values()));
        }
    }

    /** "*" (or empty) means no status filter; anything else must be a valid status. */
    private String statusFilterValue(String raw) {
        if (raw == null || raw.trim().isEmpty() || "*".equals(raw.trim())) {
            return "*";
        }
        return parseStatus(raw).name();
    }

    private String filterValue(String raw, Class<? extends Enum<?>> type) {
        if (raw == null || raw.trim().isEmpty() || "*".equals(raw.trim())) {
            return "*";
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        boolean valid = Arrays.stream(type.getEnumConstants())
                .anyMatch(constant -> constant.name().equals(upper));
        if (!valid) {
            throw new BadRequestException("Unknown " + type.getSimpleName() + " filter '" + raw + "'");
        }
        return upper;
    }

    private String likePattern(String search) {
        if (search == null || search.trim().isEmpty()) {
            return "%";
        }
        return "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
    }

    private Sort sortFor(String sort) {
        String key = sort == null ? "NEWEST" : sort.trim().toUpperCase(Locale.ROOT);
        switch (key) {
            case "OLDEST":
                return Sort.by(Sort.Direction.ASC, "createdAt");
            case "UPDATED":
                return Sort.by(Sort.Direction.DESC, "updatedAt");
            case "PRIORITY":
                return Sort.by(Sort.Order.desc("priorityRank"), Sort.Order.desc("createdAt"));
            case "NEWEST":
            default:
                return Sort.by(Sort.Direction.DESC, "createdAt");
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
