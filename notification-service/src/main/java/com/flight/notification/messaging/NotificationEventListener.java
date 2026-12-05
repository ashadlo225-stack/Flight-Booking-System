package com.flight.notification.messaging;

import com.flight.notification.dto.NotificationResponse;
import com.flight.notification.exception.NotificationDeliveryException;
import com.flight.notification.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

@Component
public class NotificationEventListener {

    private static final Logger logger = LoggerFactory.getLogger(NotificationEventListener.class);

    private static final Set<String> SUPPORTED_EVENTS = Set.of(
            "BOOKING_CONFIRMED",
            "BOOKING_CANCELLED",
            "FLIGHT_RESCHEDULED",
            "PAYMENT_SUCCESSFUL",
            "PAYMENT_FAILED",
            "INVOICE_GENERATED",
            "TAX_INVOICE",
            "REFUND_REQUESTED",
            "REFUND_APPROVED",
            "REFUND_PROCESSED",
            "REFUND_DENIED",
            "REFUND_REJECTED",
            "FLIGHT_DELAYED",
            "USER_REGISTERED",
            "PASSWORD_RESET_REQUESTED",
            "OPERATIONS_REPORT"
    );

    @Autowired
    private NotificationService notificationService;

    @RabbitListener(queues = "notification.events.queue")
    public void handleNotificationEvents(Map<String, Object> payload, Message message) {
        String routingKey = message.getMessageProperties().getReceivedRoutingKey();

        // Live coordinate updates are high frequency and never produce customer email.
        if (routingKey != null && routingKey.contains("flight.tracking.location.updated")) {
            logger.debug("Skipping periodic flight location update event.");
            return;
        }

        String eventType = payload.get("eventType") != null
                ? payload.get("eventType").toString().trim().toUpperCase()
                : mapRoutingKey(routingKey);
        if (eventType == null) {
            // e.g. booking.created: a pending booking is not a confirmation and must not
            // be emailed. Unknown events are acknowledged and ignored.
            logger.debug("No notification mapping for routing key '{}'; ignoring event.", routingKey);
            return;
        }
        if (!SUPPORTED_EVENTS.contains(eventType)) {
            logger.debug("Event type '{}' is not a supported notification; ignoring.", eventType);
            return;
        }
        payload.put("eventType", eventType);

        if (!hasRecipient(payload)) {
            // Broadcast/operational events (for example an airline-wide schedule change)
            // do not carry a personal recipient. Do not invent one and do not retry.
            logger.info("Event {} has no recipient address; no email will be sent.", eventType);
            return;
        }

        Long bookingId = extractLong(payload.get("bookingId"));
        logger.info("Processing notification event type={}, bookingId={}, routingKey={}",
                eventType, bookingId, routingKey);

        try {
            NotificationResponse response = notificationService.processEventWithPdf(payload);
            if (response != null && "FAILED".equalsIgnoreCase(response.getStatus())) {
                // The FAILED record is already committed by the service. Rethrowing lets the
                // container's bounded retry policy try again; after the last attempt RabbitMQ
                // drops the message instead of retrying forever.
                throw new NotificationDeliveryException(
                        "Email delivery failed for event " + eventType + " (recipient " + response.getRecipient() + ")");
            }
        } catch (NotificationDeliveryException e) {
            logger.warn("Notification delivery attempt failed for event {}: {}", eventType, e.getMessage());
            throw e;
        } catch (Exception e) {
            // Template, PDF or persistence failures are retried as well; the final failed
            // attempt is logged without exposing the payload or credentials.
            logger.warn("Notification event {} could not be processed: {}: {}",
                    eventType, e.getClass().getSimpleName(), e.getMessage());
            throw new NotificationDeliveryException("Notification processing failed for " + eventType, e);
        }
    }

    private boolean hasRecipient(Map<String, Object> payload) {
        for (String key : new String[]{"email", "recipient", "passengerEmail", "to"}) {
            Object value = payload.get(key);
            if (value != null && !value.toString().isBlank()) {
                return true;
            }
        }
        return false;
    }

    private String mapRoutingKey(String routingKey) {
        if (routingKey == null) {
            return null;
        }
        if (routingKey.contains("booking.confirmed")) return "BOOKING_CONFIRMED";
        if (routingKey.contains("booking.cancelled")) return "BOOKING_CANCELLED";
        if (routingKey.contains("booking.rescheduled")) return "FLIGHT_RESCHEDULED";
        if (routingKey.contains("flight.rescheduled")) return "FLIGHT_RESCHEDULED";
        if (routingKey.contains("flight.tracking.delayed")) return "FLIGHT_DELAYED";
        if (routingKey.contains("auth.user.registered")) return "USER_REGISTERED";
        if (routingKey.contains("auth.password.reset")) return "PASSWORD_RESET_REQUESTED";
        if (routingKey.contains("payment.success")) return "PAYMENT_SUCCESSFUL";
        if (routingKey.contains("payment.failed")) return "PAYMENT_FAILED";
        if (routingKey.contains("payment.refunded")) return "REFUND_PROCESSED";
        return null;
    }

    private Long extractLong(Object obj) {
        if (obj instanceof Number) {
            return ((Number) obj).longValue();
        } else if (obj instanceof String) {
            try {
                return Long.parseLong((String) obj);
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }
}
