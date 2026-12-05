package com.flight.notification.controller;

import com.flight.notification.dto.NotificationRequest;
import com.flight.notification.dto.NotificationResponse;
import com.flight.notification.service.NotificationService;
import com.flight.notification.service.PdfGeneratorService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping({"/api/notifications", "/notifications"})
public class NotificationController {

    private static final Logger logger = LoggerFactory.getLogger(NotificationController.class);

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private PdfGeneratorService pdfGeneratorService;

    @PostMapping
    public ResponseEntity<NotificationResponse> sendNotification(@Valid @RequestBody NotificationRequest request) {
        logger.info("REST request to create notification for user id: {}", request.getUserId());
        NotificationResponse response = notificationService.sendNotification(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @PostMapping("/process-event")
    public ResponseEntity<NotificationResponse> processEventWithPdf(@RequestBody Map<String, Object> payload) {
        logger.info("REST request to process event with PDF: {}", payload.get("eventType"));
        NotificationResponse response = notificationService.processEventWithPdf(payload);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/booking-confirmed")
    public ResponseEntity<NotificationResponse> notifyBookingConfirmed(@RequestBody Map<String, Object> payload) {
        Map<String, Object> data = new HashMap<>(payload);
        data.put("eventType", "BOOKING_CONFIRMED");
        return ResponseEntity.ok(notificationService.processEventWithPdf(data));
    }

    @PostMapping("/invoice")
    public ResponseEntity<NotificationResponse> notifyTaxInvoice(@RequestBody Map<String, Object> payload) {
        Map<String, Object> data = new HashMap<>(payload);
        data.put("eventType", "TAX_INVOICE");
        return ResponseEntity.ok(notificationService.processEventWithPdf(data));
    }

    @PostMapping("/booking-cancelled")
    public ResponseEntity<NotificationResponse> notifyBookingCancelled(@RequestBody Map<String, Object> payload) {
        Map<String, Object> data = new HashMap<>(payload);
        data.put("eventType", "BOOKING_CANCELLED");
        return ResponseEntity.ok(notificationService.processEventWithPdf(data));
    }

    @PostMapping("/refund-requested")
    public ResponseEntity<NotificationResponse> notifyRefundRequested(@RequestBody Map<String, Object> payload) {
        Map<String, Object> data = new HashMap<>(payload);
        data.put("eventType", "REFUND_REQUESTED");
        return ResponseEntity.ok(notificationService.processEventWithPdf(data));
    }

    @PostMapping("/refund-approved")
    public ResponseEntity<NotificationResponse> notifyRefundApproved(@RequestBody Map<String, Object> payload) {
        Map<String, Object> data = new HashMap<>(payload);
        data.put("eventType", "REFUND_APPROVED");
        return ResponseEntity.ok(notificationService.processEventWithPdf(data));
    }

    @PostMapping("/refund-denied")
    public ResponseEntity<NotificationResponse> notifyRefundDenied(@RequestBody Map<String, Object> payload) {
        Map<String, Object> data = new HashMap<>(payload);
        data.put("eventType", "REFUND_DENIED");
        return ResponseEntity.ok(notificationService.processEventWithPdf(data));
    }

    @PostMapping("/flight-rescheduled")
    public ResponseEntity<NotificationResponse> notifyFlightRescheduled(@RequestBody Map<String, Object> payload) {
        Map<String, Object> data = new HashMap<>(payload);
        data.put("eventType", "FLIGHT_RESCHEDULED");
        return ResponseEntity.ok(notificationService.processEventWithPdf(data));
    }

    @PostMapping("/flight-delayed")
    public ResponseEntity<NotificationResponse> notifyFlightDelayed(@RequestBody Map<String, Object> payload) {
        Map<String, Object> data = new HashMap<>(payload);
        data.put("eventType", "FLIGHT_DELAYED");
        return ResponseEntity.ok(notificationService.processEventWithPdf(data));
    }

    @PostMapping("/user-registered")
    public ResponseEntity<NotificationResponse> notifyUserRegistered(@RequestBody Map<String, Object> payload) {
        Map<String, Object> data = new HashMap<>(payload);
        data.put("eventType", "USER_REGISTERED");
        return ResponseEntity.ok(notificationService.processEventWithPdf(data));
    }

    @PostMapping("/password-reset")
    public ResponseEntity<NotificationResponse> notifyPasswordReset(@RequestBody Map<String, Object> payload) {
        Map<String, Object> data = new HashMap<>(payload);
        data.put("eventType", "PASSWORD_RESET_REQUESTED");
        return ResponseEntity.ok(notificationService.processEventWithPdf(data));
    }

    @PostMapping("/operations-report")
    public ResponseEntity<NotificationResponse> notifyOperationsReport(@RequestBody Map<String, Object> payload) {
        Map<String, Object> data = new HashMap<>(payload);
        data.put("eventType", "OPERATIONS_REPORT");
        return ResponseEntity.ok(notificationService.processEventWithPdf(data));
    }

    @PostMapping("/operations-report/download")
    public ResponseEntity<byte[]> downloadOperationsReportPdf(@RequestBody Map<String, Object> payload) {
        byte[] pdf = pdfGeneratorService.generateOperationsReportPdf(payload);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"SkyWings_Operations_Report.pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @GetMapping
    public ResponseEntity<List<NotificationResponse>> getAllNotifications() {
        logger.info("REST request to get all notifications");
        List<NotificationResponse> notifications = notificationService.getAllNotifications();
        return ResponseEntity.ok(notifications);
    }

    @GetMapping("/{id}")
    public ResponseEntity<NotificationResponse> getNotificationById(@PathVariable("id") Long id) {
        logger.info("REST request to get notification id: {}", id);
        NotificationResponse notification = notificationService.getNotificationById(id);
        return ResponseEntity.ok(notification);
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<List<NotificationResponse>> getNotificationsByUserId(@PathVariable("userId") Long userId) {
        logger.info("REST request to get notifications for user id: {}", userId);
        List<NotificationResponse> notifications = notificationService.getNotificationsByUserId(userId);
        return ResponseEntity.ok(notifications);
    }

    @GetMapping("/booking/{bookingId}")
    public ResponseEntity<List<NotificationResponse>> getNotificationsByBookingId(@PathVariable("bookingId") Long bookingId) {
        logger.info("REST request to get notifications for booking id: {}", bookingId);
        List<NotificationResponse> notifications = notificationService.getNotificationsByBookingId(bookingId);
        return ResponseEntity.ok(notifications);
    }
}
