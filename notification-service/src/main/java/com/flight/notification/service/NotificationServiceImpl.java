package com.flight.notification.service;

import com.flight.notification.dto.NotificationRequest;
import com.flight.notification.dto.NotificationResponse;
import com.flight.notification.entity.Notification;
import com.flight.notification.exception.ResourceNotFoundException;
import com.flight.notification.repository.NotificationRepository;
import com.flight.notification.util.EmailTemplateBuilder;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@Transactional
public class NotificationServiceImpl implements NotificationService {

    private static final Logger logger = LoggerFactory.getLogger(NotificationServiceImpl.class);

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private static final DateTimeFormatter DISPLAY_FORMATTER =
            DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a");

    private static final DateTimeFormatter DATE_TIME_FORMATTERS[] = {
            DateTimeFormatter.ISO_LOCAL_DATE_TIME,
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd hh:mm a", Locale.ENGLISH)
    };

    private static final DateTimeFormatter TIME_FORMATTERS[] = {
            DateTimeFormatter.ISO_LOCAL_TIME,
            DateTimeFormatter.ofPattern("HH:mm:ss"),
            DateTimeFormatter.ofPattern("HH:mm"),
            DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH)
    };

    private static final String STATUS_SENT = "SENT";
    private static final String STATUS_FAILED = "FAILED";
    private static final String UNCONFIGURED_RECIPIENT = "UNCONFIGURED";

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired(required = false)
    private JavaMailSender mailSender;

    /** Optional second Gmail account, used when the primary one hits its daily limit. */
    @Autowired(required = false)
    private FallbackMailSender fallbackMailSender;

    /** While set to a future time, the primary account is skipped (it reported its sending limit). */
    private volatile LocalDateTime primaryUnavailableUntil;

    @Autowired
    private PdfGeneratorService pdfGeneratorService;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${spring.mail.password:}")
    private String mailPassword;

    @Value("${notifications.from:}")
    private String configuredFrom;

    /** Receives a copy of every email, so the owner sees what customers receive. Empty disables it. */
    @Value("${app.mail.copy-to:}")
    private String copyTo;

    @Override
    public NotificationResponse sendNotification(NotificationRequest request) {
        return sendNotificationWithPdf(
                request.getRecipient(),
                request.getSubject(),
                request.getMessage(),
                null,
                null,
                request.getUserId(),
                request.getBookingId(),
                null
        );
    }

    @Override
    public NotificationResponse sendHtmlNotification(String to, String subject, String htmlBody,
                                                     Long userId, Long bookingId, String eventId) {
        return sendNotificationWithPdf(to, subject, htmlBody, null, null, userId, bookingId, eventId);
    }

    @Override
    public NotificationResponse sendNotificationWithPdf(String to, String subject, String htmlBody,
                                                        byte[] pdfBytes, String attachmentFilename,
                                                        Long userId, Long bookingId, String eventId) {
        String normalizedEventId = normalizeEventId(eventId);
        Notification existing = null;
        if (normalizedEventId != null) {
            existing = notificationRepository.findFirstByEventId(normalizedEventId).orElse(null);
            if (existing != null && STATUS_SENT.equalsIgnoreCase(existing.getStatus())) {
                logger.info("Idempotency check: notification for eventId {} was already delivered. Skipping duplicate email.",
                        normalizedEventId);
                return mapToNotificationResponse(existing);
            }
        }

        String targetRecipient = normalizeEmail(to);
        // Placeholder addresses (example.com, *.test, ...) can never receive mail. Instead of sending
        // to them, which only produces bounces and uses up the Gmail daily limit, the message goes to the
        // owner's copy address. This applies only when app.mail.copy-to is set.
        String ownerAddress = normalizeEmail(copyTo);
        if (targetRecipient != null && ownerAddress != null && isPlaceholderAddress(targetRecipient)) {
            logger.info("Recipient {} is a placeholder address that cannot receive mail; sending to the owner address instead.",
                    targetRecipient);
            targetRecipient = ownerAddress;
        }
        String deliveryStatus;
        if (targetRecipient == null) {
            // Never substitute a hardcoded mailbox: an email without a real recipient is
            // recorded as a failed attempt so the missing address is visible to operators.
            logger.warn("Notification '{}' has no valid recipient address; refusing to send.", subject);
            targetRecipient = UNCONFIGURED_RECIPIENT;
            deliveryStatus = STATUS_FAILED;
        } else {
            String deliveryError = dispatchEmail(targetRecipient, subject, htmlBody, pdfBytes, attachmentFilename);
            deliveryStatus = deliveryError == null ? STATUS_SENT : STATUS_FAILED;
            if (deliveryError != null) {
                logger.warn("Email delivery FAILED for recipient {} (subject '{}'): {}",
                        targetRecipient, subject, deliveryError);
            } else {
                logger.info("Email delivered to SMTP server for recipient {} (subject '{}')",
                        targetRecipient, subject);
            }
        }

        Notification notification = existing != null ? existing : new Notification();
        notification.setUserId(userId);
        notification.setBookingId(bookingId);
        notification.setNotificationType("EMAIL");
        notification.setEventId(normalizedEventId);
        notification.setRecipient(targetRecipient);
        notification.setSubject(subject);
        notification.setMessage(htmlBody != null ? htmlBody : "");
        notification.setStatus(deliveryStatus);
        notification.setCreatedAt(LocalDateTime.now());

        return mapToNotificationResponse(notificationRepository.save(notification));
    }

    /**
     * Attempts one SMTP send. Returns null on success or a diagnostic string on failure.
     * Credentials and message bodies are never logged here.
     */
    private String dispatchEmail(String to, String subject, String htmlBody,
                                 byte[] pdfBytes, String attachmentFilename) {
        boolean fallbackReady = fallbackMailSender != null && fallbackMailSender.isConfigured();
        boolean primarySkipped = primaryUnavailableUntil != null
                && LocalDateTime.now().isBefore(primaryUnavailableUntil) && fallbackReady;
        if (primarySkipped) {
            return sendWithFallback(to, subject, htmlBody, pdfBytes, attachmentFilename);
        }

        if (mailSender == null) {
            return "JavaMailSender is not configured. Set MAIL_USERNAME and MAIL_PASSWORD (and optionally MAIL_FROM).";
        }
        if (mailUsername == null || mailUsername.isBlank() || mailPassword == null || mailPassword.isBlank()) {
            return "SMTP credentials are not configured. Set the MAIL_USERNAME and MAIL_PASSWORD environment variables.";
        }
        String from = resolveFromAddress();
        if (from == null) {
            return "No sender address is configured. Set MAIL_FROM or MAIL_USERNAME.";
        }
        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");
            helper.setFrom(from);
            helper.setTo(to);
            addCopy(helper, to);
            helper.setSubject(subject);
            helper.setText(htmlBody != null ? htmlBody : "", true);

            if (pdfBytes != null && pdfBytes.length > 0 && attachmentFilename != null) {
                helper.addAttachment(attachmentFilename, new ByteArrayResource(pdfBytes), "application/pdf");
            }

            mailSender.send(mimeMessage);
            return null;
        } catch (Exception e) {
            if (fallbackReady && isLimitOrLoginError(e)) {
                // Gmail refuses this account for now; remember it and send through the fallback account.
                primaryUnavailableUntil = LocalDateTime.now().plusHours(
                        String.valueOf(e.getMessage()).contains("535") ? 1 : 24);
                logger.warn("Primary mail account unavailable ({}); switching to the fallback account.",
                        e.getClass().getSimpleName());
                return sendWithFallback(to, subject, htmlBody, pdfBytes, attachmentFilename);
            }
            // Log the exception type and message only; never the SMTP password or the body.
            return e.getClass().getSimpleName() + ": " + (e.getMessage() != null ? e.getMessage() : "SMTP send failed");
        }
    }

    /** True for reserved domains that are guaranteed never to receive real mail. */
    private boolean isPlaceholderAddress(String email) {
        String domain = email.substring(email.lastIndexOf('@') + 1).toLowerCase(Locale.ROOT);
        return domain.equals("example.com") || domain.equals("example.net") || domain.equals("example.org")
                || domain.equals("localhost") || domain.endsWith(".localhost")
                || domain.endsWith(".example") || domain.endsWith(".test") || domain.endsWith(".invalid");
    }

    /** Adds the owner's copy-to address (app.mail.copy-to) unless it is already the recipient. */
    private void addCopy(MimeMessageHelper helper, String to) throws jakarta.mail.MessagingException {
        String copy = normalizeEmail(copyTo);
        if (copy != null && !copy.equalsIgnoreCase(to)) {
            helper.addCc(copy);
        }
    }

    /** Sends through the fallback Gmail account. Returns null on success or a diagnostic string. */
    private String sendWithFallback(String to, String subject, String htmlBody,
                                    byte[] pdfBytes, String attachmentFilename) {
        try {
            fallbackMailSender.send((helper, from) -> {
                helper.setFrom(from);
                helper.setTo(to);
                addCopy(helper, to);
                helper.setSubject(subject);
                helper.setText(htmlBody != null ? htmlBody : "", true);

                if (pdfBytes != null && pdfBytes.length > 0 && attachmentFilename != null) {
                    helper.addAttachment(attachmentFilename, new ByteArrayResource(pdfBytes), "application/pdf");
                }
            });
            return null;
        } catch (Exception e) {
            return "Fallback sender: " + e.getClass().getSimpleName() + ": "
                    + (e.getMessage() != null ? e.getMessage() : "SMTP send failed");
        }
    }

    /** True when Gmail reports the daily sending limit (5.4.5) or rejects the login (535). */
    private boolean isLimitOrLoginError(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            String msg = String.valueOf(t.getMessage());
            if (msg.contains("5.4.5") || msg.contains("sending limit") || msg.contains("535")
                    || t.getClass().getSimpleName().contains("AuthenticationFailed")) {
                return true;
            }
        }
        return false;
    }

    private String resolveFromAddress() {
        if (configuredFrom != null && !configuredFrom.isBlank()) {
            String configured = normalizeEmail(configuredFrom);
            if (configured != null) {
                return configured;
            }
            logger.warn("Configured MAIL_FROM is not a valid email address; falling back to MAIL_USERNAME.");
        }
        return normalizeEmail(mailUsername);
    }

    private String normalizeEmail(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String candidate = raw.trim();
        if (candidate.startsWith("<") && candidate.endsWith(">")) {
            candidate = candidate.substring(1, candidate.length() - 1).trim();
        }
        return EMAIL_PATTERN.matcher(candidate).matches() ? candidate : null;
    }

    private String normalizeEventId(String eventId) {
        return eventId == null || eventId.isBlank() ? null : eventId.trim();
    }

    @Override
    public NotificationResponse processEventWithPdf(Map<String, Object> payload) {
        String eventType = text(payload.get("eventType"));
        if (eventType == null) {
            logger.warn("Notification event has no eventType; ignoring.");
            return null;
        }
        eventType = eventType.toUpperCase(Locale.ROOT);

        String recipient = firstNonBlank(
                text(payload.get("email")),
                text(payload.get("recipient")),
                text(payload.get("passengerEmail")),
                text(payload.get("to")));
        Long userId = extractLong(payload.get("userId"));
        Long bookingId = extractLong(payload.get("bookingId"));
        String eventId = resolveEventId(payload, eventType, bookingId);

        String bookingRef = firstNonBlank(text(payload.get("bookingReference")), text(payload.get("pnr")));
        if (bookingRef == null) {
            bookingRef = bookingId != null ? "BOOKING-" + bookingId : "N/A";
        }
        String passengerName = firstNonBlank(text(payload.get("passengerName")), text(payload.get("fullName")), "Valued Customer");
        String flightNumber = firstNonBlank(text(payload.get("flightNumber")), "N/A");
        String origin = firstNonBlank(text(payload.get("source")), text(payload.get("origin")), "N/A");
        String destination = firstNonBlank(text(payload.get("destination")), "N/A");
        String seatNumber = firstNonBlank(text(payload.get("seatNumber")), "Not assigned");
        Double amount = extractDouble(firstNonNull(payload.get("fareAmount"), payload.get("amount"), payload.get("totalAmount")));
        if (amount == null) {
            amount = 0.0;
        }

        String subject;
        String htmlBody;
        byte[] pdfBytes = null;
        String attachmentName = null;

        switch (eventType) {
            case "BOOKING_CONFIRMED": {
                LocalDateTime departure = resolveDeparture(payload);
                if (departure != null) {
                    payload.put("departureTime", departure.format(DISPLAY_FORMATTER));
                }
                subject = "✈️ Booking Confirmed: " + bookingRef + " (" + flightNumber + ") - SkyWings";
                htmlBody = EmailTemplateBuilder.buildBookingConfirmedTemplate(
                        passengerName, bookingRef, flightNumber, origin, destination, seatNumber, amount, departure);
                pdfBytes = pdfGeneratorService.generateETicketPdf(payload);
                attachmentName = "ETicket_" + safeFilePart(bookingRef) + ".pdf";
                break;
            }

            case "PAYMENT_SUCCESSFUL": {
                String paymentRef = firstNonBlank(text(payload.get("paymentReference")), "N/A");
                String paymentMethod = firstNonBlank(text(payload.get("paymentMethod")), "N/A");
                subject = "✅ Payment Successful: " + bookingRef + " - SkyWings";
                htmlBody = EmailTemplateBuilder.buildPaymentSuccessfulTemplate(
                        passengerName, paymentRef, bookingRef, amount, paymentMethod);
                // The payment receipt carries the official invoice generated for this payment.
                pdfBytes = pdfGeneratorService.generateTaxInvoicePdf(payload);
                attachmentName = "Tax_Invoice_" + safeFilePart(bookingRef) + ".pdf";
                break;
            }

            case "PAYMENT_FAILED": {
                String paymentRef = firstNonBlank(text(payload.get("paymentReference")), "N/A");
                String reason = firstNonBlank(text(payload.get("reason")), text(payload.get("failureReason")),
                        "The payment was declined by the issuing bank.");
                subject = "❌ Payment Failed: " + bookingRef + " - SkyWings";
                htmlBody = EmailTemplateBuilder.buildPaymentFailedTemplate(
                        passengerName, paymentRef, bookingRef, amount, reason);
                break;
            }

            case "INVOICE_GENERATED":
            case "TAX_INVOICE": {
                subject = "📄 Official Tax Invoice: INV-" + bookingRef + " - SkyWings Airlines";
                htmlBody = EmailTemplateBuilder.buildTaxInvoiceTemplate(passengerName, bookingRef, flightNumber, amount);
                pdfBytes = pdfGeneratorService.generateTaxInvoicePdf(payload);
                attachmentName = "Tax_Invoice_" + safeFilePart(bookingRef) + ".pdf";
                break;
            }

            case "BOOKING_CANCELLED": {
                Integer refundPct = extractInteger(payload.get("refundPercentage"));
                if (refundPct == null) {
                    refundPct = 0;
                }
                Double refundAmt = extractDouble(payload.get("refundAmount"));
                if (refundAmt == null) {
                    refundAmt = 0.0;
                }

                subject = "🚫 Booking Cancellation & Refund Summary: " + bookingRef;
                htmlBody = EmailTemplateBuilder.buildBookingCancelledTemplate(
                        passengerName, bookingRef, flightNumber, amount, refundPct, refundAmt);
                pdfBytes = pdfGeneratorService.generateCancellationPdf(payload);
                attachmentName = "Cancellation_Summary_" + safeFilePart(bookingRef) + ".pdf";
                break;
            }

            case "REFUND_REQUESTED": {
                String reasonReq = firstNonBlank(text(payload.get("reason")), "Customer cancellation request");
                subject = "⏳ Refund Request Acknowledged: " + bookingRef;
                htmlBody = EmailTemplateBuilder.buildRefundRequestTemplate(passengerName, bookingRef, amount, reasonReq);
                pdfBytes = pdfGeneratorService.generateRefundRequestPdf(payload);
                attachmentName = "Refund_Request_" + safeFilePart(bookingRef) + ".pdf";
                break;
            }

            case "REFUND_APPROVED":
            case "REFUND_PROCESSED": {
                String payRef = firstNonBlank(text(payload.get("paymentReference")), "N/A");
                Double approvedAmt = extractDouble(firstNonNull(payload.get("refundAmount"), payload.get("amount")));
                if (approvedAmt == null) {
                    approvedAmt = amount;
                }

                subject = "✅ Refund Approved & Credit Note: " + bookingRef;
                htmlBody = EmailTemplateBuilder.buildRefundProcessedTemplate(passengerName, bookingRef, approvedAmt, payRef);
                pdfBytes = pdfGeneratorService.generateRefundApprovedPdf(payload);
                attachmentName = "Refund_Approval_" + safeFilePart(bookingRef) + ".pdf";
                break;
            }

            case "REFUND_DENIED":
            case "REFUND_REJECTED": {
                String denyReason = firstNonBlank(text(payload.get("reason")),
                        "Cancellation outside refund window per fare rules.");
                subject = "❌ Refund Review Decision: " + bookingRef;
                htmlBody = EmailTemplateBuilder.buildRefundDeniedTemplate(passengerName, bookingRef, denyReason);
                pdfBytes = pdfGeneratorService.generateRefundDeniedPdf(payload);
                attachmentName = "Refund_Decision_" + safeFilePart(bookingRef) + ".pdf";
                break;
            }

            case "FLIGHT_RESCHEDULED": {
                LocalDateTime oldDep = resolveDateTime(payload, "oldDepartureDateTime", "oldDepartureDate", "oldDepartureTime");
                LocalDateTime newDep = resolveDateTime(payload, "newDepartureDateTime", "newDepartureDate", "newDepartureTime");
                if (newDep == null) {
                    newDep = resolveDeparture(payload);
                }
                payload.putIfAbsent("origin", origin);
                payload.putIfAbsent("destination", destination);
                // Event dates arrive as arrays; replace them with display text for the PDF
                if (oldDep != null) {
                    payload.put("oldDepartureTime", oldDep.format(DISPLAY_FORMATTER));
                }
                if (newDep != null) {
                    payload.put("newDepartureTime", newDep.format(DISPLAY_FORMATTER));
                }

                subject = "🕒 Flight Schedule Update: " + flightNumber + " (" + origin + " to " + destination + ")";
                htmlBody = EmailTemplateBuilder.buildFlightRescheduledTemplate(
                        passengerName, flightNumber, origin, destination, oldDep, newDep);
                pdfBytes = pdfGeneratorService.generateRescheduledPdf(payload);
                attachmentName = "Rescheduled_Flight_" + safeFilePart(flightNumber) + ".pdf";
                break;
            }

            case "FLIGHT_DELAYED": {
                Integer delayMin = extractInteger(payload.get("delayMinutes"));
                if (delayMin == null) {
                    delayMin = 0;
                }
                String delayReason = firstNonBlank(text(payload.get("delayReason")),
                        "Air Traffic Control (ATC) sequencing");
                LocalDateTime revisedDep = resolveDateTime(payload, "newDepartureDateTime",
                        "newDepartureDate", "newDepartureTime");
                if (revisedDep != null) {
                    payload.put("newDepartureTime", revisedDep.format(DISPLAY_FORMATTER));
                }
                subject = "⚠️ Flight Delay Advisory: " + flightNumber + " (" + delayMin + " Mins Delay)";
                htmlBody = EmailTemplateBuilder.buildFlightDelayedTemplate(
                        passengerName, flightNumber, origin, destination, delayMin, delayReason, revisedDep);
                pdfBytes = pdfGeneratorService.generateFlightDelayPdf(payload);
                attachmentName = "Flight_Delay_Advisory_" + safeFilePart(flightNumber) + ".pdf";
                break;
            }

            case "USER_REGISTERED": {
                subject = "🎉 Welcome to SkyWings Airlines – Your Membership Pass";
                htmlBody = EmailTemplateBuilder.buildWelcomeTemplate(passengerName, recipient != null ? recipient : "");
                pdfBytes = pdfGeneratorService.generateWelcomeKitPdf(payload);
                attachmentName = "SkyWings_Welcome_Kit.pdf";
                break;
            }

            case "PASSWORD_RESET_REQUESTED":
            case "FORGOT_PASSWORD": {
                String otp = text(payload.get("resetToken"));
                if (otp == null) {
                    // Never send a fallback OTP: a hardcoded code would let anyone reset an account.
                    logger.error("Password reset notification rejected: resetToken is missing from the event.");
                    return null;
                }
                subject = "🔐 SkyWings Password Reset OTP: " + otp;
                htmlBody = EmailTemplateBuilder.buildPasswordResetTemplate(recipient != null ? recipient : "", otp);
                break;
            }

            case "OPERATIONS_REPORT": {
                subject = "📊 SkyWings Executive Operations Report ("
                        + LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd MMM yyyy")) + ")";
                htmlBody = EmailTemplateBuilder.buildOperationsReportTemplate(payload);
                pdfBytes = pdfGeneratorService.generateOperationsReportPdf(payload);
                attachmentName = "SkyWings_Operations_Report_" + System.currentTimeMillis() + ".pdf";
                break;
            }

            default:
                logger.warn("Unsupported notification event type '{}'; no email generated.", eventType);
                return null;
        }

        return sendNotificationWithPdf(recipient, subject, htmlBody, pdfBytes, attachmentName,
                userId, bookingId, eventId);
    }

    /**
     * A stable key for broker redeliveries and duplicate business events. Publishers may
     * supply eventId explicitly; otherwise the key is derived from the business identity
     * of the event rather than the transient payload timestamp.
     */
    private String resolveEventId(Map<String, Object> payload, String eventType, Long bookingId) {
        String explicit = text(payload.get("eventId"));
        if (explicit != null) {
            return explicit;
        }
        String paymentReference = text(payload.get("paymentReference"));
        String bookingIdentity = bookingId != null ? String.valueOf(bookingId)
                : firstNonBlank(text(payload.get("bookingReference")), "unknown");

        switch (eventType) {
            case "BOOKING_CONFIRMED":
            case "BOOKING_CANCELLED":
            case "PAYMENT_SUCCESSFUL":
            case "PAYMENT_FAILED":
            case "INVOICE_GENERATED":
            case "TAX_INVOICE":
            case "REFUND_REQUESTED":
            case "REFUND_APPROVED":
            case "REFUND_PROCESSED":
            case "REFUND_DENIED":
            case "REFUND_REJECTED":
                return eventType + ":" + bookingIdentity
                        + (paymentReference != null ? ":" + paymentReference : "");
            case "FLIGHT_RESCHEDULED": {
                String newFlight = firstNonBlank(text(payload.get("newFlightNumber")), text(payload.get("flightNumber")), "unknown");
                String departure = firstNonBlank(
                        text(payload.get("newDepartureDateTime")),
                        text(payload.get("newDepartureDate")),
                        text(payload.get("departureDate")),
                        "unknown");
                return eventType + ":" + bookingIdentity + ":" + newFlight + ":" + departure;
            }
            case "FLIGHT_DELAYED": {
                String flight = firstNonBlank(text(payload.get("flightNumber")), "unknown");
                String revision = firstNonBlank(
                        text(payload.get("newDepartureDateTime")),
                        text(payload.get("departureDate")),
                        text(payload.get("timestamp")),
                        "unknown");
                return eventType + ":" + flight + ":" + revision;
            }
            case "USER_REGISTERED":
                return eventType + ":" + firstNonBlank(text(payload.get("email")), "unknown");
            case "PASSWORD_RESET_REQUESTED":
            case "FORGOT_PASSWORD":
                return null; // Each request is a distinct security event.
            case "OPERATIONS_REPORT":
                return null; // Operator may intentionally send the report more than once.
            default:
                return eventType + ":" + bookingIdentity;
        }
    }

    private LocalDateTime resolveDeparture(Map<String, Object> payload) {
        return resolveDateTime(payload, "departureDateTime", "departureDate", "departureTime");
    }

    private LocalDateTime resolveDateTime(Map<String, Object> payload,
                                          String dateTimeKey, String dateKey, String timeKey) {
        LocalDateTime explicit = parseDateTime(payload.get(dateTimeKey));
        if (explicit != null) {
            return explicit;
        }
        LocalDate date = parseDate(payload.get(dateKey));
        LocalTime time = parseTime(payload.get(timeKey));
        if (date != null) {
            return LocalDateTime.of(date, time != null ? time : LocalTime.MIDNIGHT);
        }
        // Delay events carry the revised departure as a full date-time under the time key
        return parseDateTime(payload.get(timeKey));
    }

    private LocalDateTime parseDateTime(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDateTime) {
            return (LocalDateTime) value;
        }
        if (value instanceof List<?> parts && parts.size() >= 5 && parts.stream().allMatch(p -> p instanceof Number)) {
            // Jackson writes LocalDateTime as [year, month, day, hour, minute, ...]
            return LocalDateTime.of(((Number) parts.get(0)).intValue(), ((Number) parts.get(1)).intValue(),
                    ((Number) parts.get(2)).intValue(), ((Number) parts.get(3)).intValue(), ((Number) parts.get(4)).intValue());
        }
        String raw = value.toString().trim();
        if (raw.isEmpty()) {
            return null;
        }
        // Some payloads combine date and time in one string.
        for (DateTimeFormatter formatter : DATE_TIME_FORMATTERS) {
            try {
                return LocalDateTime.parse(raw, formatter);
            } catch (DateTimeParseException ignored) {
            }
        }
        LocalDate date = parseDate(raw);
        return date != null ? date.atStartOfDay() : null;
    }

    private LocalDate parseDate(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDate) {
            return (LocalDate) value;
        }
        if (value instanceof List<?> parts && parts.size() >= 3 && parts.stream().allMatch(p -> p instanceof Number)) {
            // Jackson writes LocalDate as [year, month, day]
            return LocalDate.of(((Number) parts.get(0)).intValue(), ((Number) parts.get(1)).intValue(),
                    ((Number) parts.get(2)).intValue());
        }
        String raw = value.toString().trim();
        if (raw.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(raw, DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private LocalTime parseTime(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalTime) {
            return (LocalTime) value;
        }
        if (value instanceof List<?> parts && parts.size() >= 2 && parts.size() <= 4
                && parts.stream().allMatch(p -> p instanceof Number)) {
            // Jackson writes LocalTime as [hour, minute] (optionally seconds, nanos); longer arrays are date-times
            return LocalTime.of(((Number) parts.get(0)).intValue(), ((Number) parts.get(1)).intValue());
        }
        String raw = value.toString().trim();
        if (raw.isEmpty()) {
            return null;
        }
        for (DateTimeFormatter formatter : TIME_FORMATTERS) {
            try {
                return LocalTime.parse(raw, formatter);
            } catch (DateTimeParseException ignored) {
            }
        }
        return null;
    }

    private String safeFilePart(String value) {
        if (value == null || value.isBlank()) {
            return "Booking";
        }
        return value.replaceAll("[^A-Za-z0-9_-]", "_");
    }

    private Object firstNonNull(Object... values) {
        for (Object value : values) {
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    private String text(Object val) {
        if (val == null) {
            return null;
        }
        String s = val.toString().trim();
        return s.isEmpty() ? null : s;
    }

    private Long extractLong(Object obj) {
        if (obj instanceof Number) return ((Number) obj).longValue();
        if (obj instanceof String) {
            try { return Long.parseLong((String) obj); } catch (Exception ignored) {}
        }
        return null;
    }

    private Double extractDouble(Object obj) {
        if (obj instanceof Number) return ((Number) obj).doubleValue();
        if (obj instanceof String) {
            try { return Double.parseDouble(((String) obj).replace(",", "")); } catch (Exception ignored) {}
        }
        return null;
    }

    private Integer extractInteger(Object obj) {
        if (obj instanceof Number) return ((Number) obj).intValue();
        if (obj instanceof String) {
            try { return Integer.parseInt((String) obj); } catch (Exception ignored) {}
        }
        return null;
    }

    @Override
    @Transactional(readOnly = true)
    public List<NotificationResponse> getAllNotifications() {
        return notificationRepository.findAll().stream()
                .map(this::mapToNotificationResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationResponse getNotificationById(Long id) {
        Notification notification = notificationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with id: " + id));
        return mapToNotificationResponse(notification);
    }

    @Override
    @Transactional(readOnly = true)
    public List<NotificationResponse> getNotificationsByUserId(Long userId) {
        return notificationRepository.findByUserId(userId).stream()
                .map(this::mapToNotificationResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<NotificationResponse> getNotificationsByBookingId(Long bookingId) {
        return notificationRepository.findByBookingId(bookingId).stream()
                .map(this::mapToNotificationResponse)
                .collect(Collectors.toList());
    }

    private NotificationResponse mapToNotificationResponse(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getUserId(),
                notification.getBookingId(),
                notification.getNotificationType(),
                notification.getRecipient(),
                notification.getSubject(),
                notification.getMessage(),
                notification.getStatus(),
                notification.getCreatedAt()
        );
    }
}
