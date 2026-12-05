package com.flight.notification.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Best-effort ticket notification dispatch.
 *
 * Reuses the existing notification service (which degrades to a QUEUED record when
 * SMTP is unavailable). It runs in its own transaction so an email problem can never
 * roll back a ticket reply or status change: ticket updates must work even when
 * mail delivery does not.
 */
@Component
public class TicketNotificationDispatcher {

    private static final Logger logger = LoggerFactory.getLogger(TicketNotificationDispatcher.class);

    private final NotificationService notificationService;

    public TicketNotificationDispatcher(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void dispatch(Long userId, String recipient, String subject, String htmlBody) {
        try {
            notificationService.sendHtmlNotification(recipient, subject, htmlBody, userId, null, null);
        } catch (Exception ex) {
            logger.warn("Support ticket notification '{}' could not be dispatched to {}: {}",
                    subject, recipient, ex.getMessage());
        }
    }
}
