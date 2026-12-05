package com.flight.notification.service;

import com.flight.notification.dto.NotificationRequest;
import com.flight.notification.dto.NotificationResponse;

import java.util.List;

public interface NotificationService {
    NotificationResponse sendNotification(NotificationRequest request);
    NotificationResponse sendHtmlNotification(String to, String subject, String htmlBody, Long userId, Long bookingId, String eventId);
    NotificationResponse sendNotificationWithPdf(String to, String subject, String htmlBody, byte[] pdfBytes, String attachmentFilename, Long userId, Long bookingId, String eventId);
    NotificationResponse processEventWithPdf(java.util.Map<String, Object> payload);
    List<NotificationResponse> getAllNotifications();
    NotificationResponse getNotificationById(Long id);
    List<NotificationResponse> getNotificationsByUserId(Long userId);
    List<NotificationResponse> getNotificationsByBookingId(Long bookingId);
}
