package com.flight.notification.service;

import com.flight.notification.dto.NotificationRequest;
import com.flight.notification.dto.NotificationResponse;
import com.flight.notification.entity.Notification;
import com.flight.notification.exception.ResourceNotFoundException;
import com.flight.notification.repository.NotificationRepository;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotificationServiceImplTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private PdfGeneratorService pdfGeneratorService;

    @Mock
    private FallbackMailSender fallbackMailSender;

    @InjectMocks
    private NotificationServiceImpl notificationService;

    private Notification sampleNotification;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(notificationService, "mailUsername", "noreply@skywings.test");
        ReflectionTestUtils.setField(notificationService, "mailPassword", "test-only-password");
        ReflectionTestUtils.setField(notificationService, "configuredFrom", "");
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(invocation -> {
            Notification notification = invocation.getArgument(0);
            if (notification.getId() == null) {
                notification.setId(1L);
            }
            if (notification.getCreatedAt() == null) {
                notification.setCreatedAt(LocalDateTime.now());
            }
            return notification;
        });

        sampleNotification = new Notification();
        sampleNotification.setId(1L);
        sampleNotification.setUserId(100L);
        sampleNotification.setBookingId(10L);
        sampleNotification.setNotificationType("EMAIL");
        sampleNotification.setRecipient("john.doe@example.com");
        sampleNotification.setSubject("Booking Confirmed - SW-101");
        sampleNotification.setMessage("Your booking has been confirmed.");
        sampleNotification.setStatus("SENT");
        sampleNotification.setCreatedAt(LocalDateTime.now());
    }

    @Test
    @DisplayName("sendNotification - sends to the supplied recipient and records SENT")
    void testSendNotification_Success() {
        NotificationRequest request = new NotificationRequest(
                100L, 10L, "EMAIL", "john.doe@example.com",
                "Booking Confirmed - SW-101", "Your booking has been confirmed.", "PENDING"
        );

        NotificationResponse response = notificationService.sendNotification(request);

        assertNotNull(response);
        assertEquals("SENT", response.getStatus());
        assertEquals("john.doe@example.com", response.getRecipient());
        verify(mailSender, times(1)).send(any(MimeMessage.class));
        verify(notificationRepository, times(1)).save(any(Notification.class));
    }

    @Test
    @DisplayName("sendNotification - SMTP failure is recorded as FAILED, never SENT")
    void testSendNotification_SmtpFailure() {
        NotificationRequest request = new NotificationRequest(
                100L, 10L, "EMAIL", "john.doe@example.com",
                "Booking Confirmed", "Message", "PENDING"
        );
        doThrow(new RuntimeException("Mail server down")).when(mailSender).send(any(MimeMessage.class));

        NotificationResponse response = notificationService.sendNotification(request);

        assertNotNull(response);
        assertEquals("FAILED", response.getStatus());
        verify(notificationRepository, times(1)).save(any(Notification.class));
    }

    @Test
    @DisplayName("sendNotification - missing SMTP configuration records FAILED and does not send")
    void testSendNotification_NoMailSender() {
        ReflectionTestUtils.setField(notificationService, "mailSender", null);
        NotificationRequest request = new NotificationRequest(
                100L, 10L, "EMAIL", "john.doe@example.com",
                "Booking Confirmed", "Message", "PENDING"
        );

        NotificationResponse response = notificationService.sendNotification(request);

        assertEquals("FAILED", response.getStatus());
        verify(notificationRepository).save(any(Notification.class));
    }

    @Test
    @DisplayName("sendNotification - missing SMTP credentials records FAILED and never touches the SMTP server")
    void testSendNotification_MissingCredentials() {
        ReflectionTestUtils.setField(notificationService, "mailPassword", "");
        NotificationRequest request = new NotificationRequest(
                100L, 10L, "EMAIL", "john.doe@example.com",
                "Booking Confirmed", "Message", "PENDING"
        );

        NotificationResponse response = notificationService.sendNotification(request);

        assertEquals("FAILED", response.getStatus());
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    @DisplayName("sendNotification - invalid recipient is rejected without using a fallback mailbox")
    void testSendNotification_InvalidRecipient() {
        NotificationRequest request = new NotificationRequest(
                100L, 10L, "EMAIL", "not-an-email",
                "Booking Confirmed", "Message", "PENDING"
        );

        NotificationResponse response = notificationService.sendNotification(request);

        assertEquals("FAILED", response.getStatus());
        assertEquals("UNCONFIGURED", response.getRecipient());
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    @DisplayName("sendNotificationWithPdf - idempotency skips an already delivered eventId")
    void testSendNotificationWithPdf_Idempotency() {
        sampleNotification.setEventId("EVT-999");
        when(notificationRepository.findFirstByEventId("EVT-999")).thenReturn(Optional.of(sampleNotification));

        NotificationResponse response = notificationService.sendNotificationWithPdf(
                "john@example.com", "Test", "HTML", null, null, 100L, 10L, "EVT-999"
        );

        assertNotNull(response);
        verify(mailSender, never()).send(any(MimeMessage.class));
        verify(notificationRepository, never()).save(any(Notification.class));
    }

    @Test
    @DisplayName("sendNotificationWithPdf - a FAILED event is retried and updated instead of duplicated")
    void testSendNotificationWithPdf_RetriesFailedEvent() {
        Notification failed = new Notification();
        failed.setId(42L);
        failed.setEventId("EVT-RETRY");
        failed.setStatus("FAILED");
        failed.setRecipient("john@example.com");
        failed.setSubject("Test");
        failed.setMessage("HTML");
        when(notificationRepository.findFirstByEventId("EVT-RETRY")).thenReturn(Optional.of(failed));

        NotificationResponse response = notificationService.sendNotificationWithPdf(
                "john@example.com", "Test", "HTML", null, null, 100L, 10L, "EVT-RETRY"
        );

        assertEquals("SENT", response.getStatus());
        assertEquals(42L, response.getId());
        verify(mailSender, times(1)).send(any(MimeMessage.class));
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(captor.capture());
        assertSame(failed, captor.getValue());
    }

    @Test
    @DisplayName("processEventWithPdf - booking confirmation uses the booking recipient and sends PDF")
    void testProcessEvent_BookingConfirmed() {
        when(pdfGeneratorService.generateETicketPdf(any())).thenReturn(new byte[]{1, 2, 3});

        NotificationResponse response = notificationService.processEventWithPdf(new java.util.HashMap<>(java.util.Map.of(
                "eventType", "BOOKING_CONFIRMED",
                "email", "passenger@example.com",
                "bookingReference", "SW-ABC123",
                "passengerName", "Test Passenger",
                "flightNumber", "SW-101",
                "source", "DEL",
                "destination", "BOM",
                "seatNumber", "7A",
                "fareAmount", 5400,
                "bookingId", 10
        )));

        assertNotNull(response);
        assertEquals("SENT", response.getStatus());
        assertEquals("passenger@example.com", response.getRecipient());
        verify(pdfGeneratorService).generateETicketPdf(any());
        verify(mailSender).send(any(MimeMessage.class));
    }

    @Test
    @DisplayName("processEventWithPdf - missing reset token is not replaced with a hardcoded OTP")
    void testProcessEvent_PasswordResetWithoutToken() {
        NotificationResponse response = notificationService.processEventWithPdf(new java.util.HashMap<>(java.util.Map.of(
                "eventType", "PASSWORD_RESET_REQUESTED",
                "email", "passenger@example.com"
        )));

        assertNull(response);
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    @DisplayName("sendNotification - switches to the fallback account when Gmail reports the daily limit")
    void testSendNotification_FallsBackWhenPrimaryLimitReached() throws Exception {
        when(fallbackMailSender.isConfigured()).thenReturn(true);
        doThrow(new RuntimeException("550-5.4.5 Daily user sending limit exceeded"))
                .when(mailSender).send(any(MimeMessage.class));
        NotificationRequest request = new NotificationRequest(
                100L, 10L, "EMAIL", "john.doe@example.com", "Booking Confirmed", "Message", "PENDING");

        NotificationResponse first = notificationService.sendNotification(request);
        NotificationResponse second = notificationService.sendNotification(request);

        assertEquals("SENT", first.getStatus());
        assertEquals("SENT", second.getStatus());
        verify(fallbackMailSender, times(2)).send(any());
        // The exhausted primary account is not retried for the second email.
        verify(mailSender, times(1)).send(any(MimeMessage.class));
    }

    @Test
    @DisplayName("sendNotification - every email is also copied to the owner's address")
    void testSendNotification_CopiesOwner() throws Exception {
        ReflectionTestUtils.setField(notificationService, "copyTo", "owner@gmail.com");
        NotificationRequest request = new NotificationRequest(
                100L, 10L, "EMAIL", "john.doe@gmail.com", "Booking Confirmed", "Message", "PENDING");

        notificationService.sendNotification(request);

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(sent.capture());
        assertEquals("john.doe@gmail.com", sent.getValue().getRecipients(jakarta.mail.Message.RecipientType.TO)[0].toString());
        assertEquals("owner@gmail.com", sent.getValue().getRecipients(jakarta.mail.Message.RecipientType.CC)[0].toString());
    }

    @Test
    @DisplayName("sendNotification - a placeholder address (example.com) is never mailed; the owner gets it instead")
    void testSendNotification_PlaceholderGoesToOwner() throws Exception {
        ReflectionTestUtils.setField(notificationService, "copyTo", "owner@gmail.com");
        NotificationRequest request = new NotificationRequest(
                100L, 10L, "EMAIL", "customer@example.com", "Booking Confirmed", "Message", "PENDING");

        NotificationResponse response = notificationService.sendNotification(request);

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, times(1)).send(sent.capture());
        assertEquals("owner@gmail.com", sent.getValue().getRecipients(jakarta.mail.Message.RecipientType.TO)[0].toString());
        assertNull(sent.getValue().getRecipients(jakarta.mail.Message.RecipientType.CC));
        assertEquals("owner@gmail.com", response.getRecipient());
        assertEquals("SENT", response.getStatus());
    }

    @Test
    @DisplayName("sendNotification - real addresses of any provider are mailed normally")
    void testSendNotification_AnyRealProviderIsMailed() throws Exception {
        ReflectionTestUtils.setField(notificationService, "copyTo", "owner@gmail.com");
        for (String address : new String[]{"a@outlook.com", "b@yahoo.com", "c@company.co.in"}) {
            NotificationRequest request = new NotificationRequest(
                    100L, 10L, "EMAIL", address, "Booking Confirmed", "Message", "PENDING");
            NotificationResponse response = notificationService.sendNotification(request);
            assertEquals(address, response.getRecipient());
        }
    }

    @Test
    @DisplayName("sendNotification - no duplicate copy when the owner is the recipient")
    void testSendNotification_NoSelfCopy() throws Exception {
        ReflectionTestUtils.setField(notificationService, "copyTo", "owner@gmail.com");
        NotificationRequest request = new NotificationRequest(
                100L, 10L, "EMAIL", "owner@gmail.com", "Booking Confirmed", "Message", "PENDING");

        notificationService.sendNotification(request);

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(sent.capture());
        assertNull(sent.getValue().getRecipients(jakarta.mail.Message.RecipientType.CC));
    }

    @Test
    @DisplayName("sendNotification - an ordinary SMTP error does not switch accounts")
    void testSendNotification_NoFallbackForOrdinaryError() throws Exception {
        when(fallbackMailSender.isConfigured()).thenReturn(true);
        doThrow(new RuntimeException("Mail server down")).when(mailSender).send(any(MimeMessage.class));
        NotificationRequest request = new NotificationRequest(
                100L, 10L, "EMAIL", "john.doe@example.com", "Booking Confirmed", "Message", "PENDING");

        NotificationResponse response = notificationService.sendNotification(request);

        assertEquals("FAILED", response.getStatus());
        verify(fallbackMailSender, never()).send(any());
    }

    @Test
    @DisplayName("processEventWithPdf - booking confirmation shows the real departure from array-style dates")
    void testProcessEvent_BookingConfirmedUsesRealDeparture() {
        java.util.Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("eventType", "BOOKING_CONFIRMED");
        payload.put("email", "passenger@example.com");
        payload.put("bookingReference", "SW-DEP001");
        payload.put("passengerName", "Test Passenger");
        payload.put("flightNumber", "SW-777");
        payload.put("source", "DEL");
        payload.put("destination", "BOM");
        payload.put("departureDate", List.of(2026, 10, 27));
        payload.put("departureTime", List.of(10, 30));

        notificationService.processEventWithPdf(payload);

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(saved.capture());
        assertTrue(saved.getValue().getMessage().contains("27 Oct 2026"),
                "email should show the real departure date");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<java.util.Map<String, Object>> pdfData = ArgumentCaptor.forClass(java.util.Map.class);
        verify(pdfGeneratorService).generateETicketPdf(pdfData.capture());
        assertTrue(String.valueOf(pdfData.getValue().get("departureTime")).contains("27 Oct 2026"),
                "e-ticket PDF should receive display text, not an array");
    }

    @Test
    @DisplayName("processEventWithPdf - delay advisory reads the revised departure from a full date-time")
    void testProcessEvent_FlightDelayedUsesRevisedDeparture() {
        java.util.Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("eventType", "FLIGHT_DELAYED");
        payload.put("email", "passenger@example.com");
        payload.put("flightNumber", "SW-777");
        payload.put("origin", "DEL");
        payload.put("destination", "BOM");
        payload.put("delayMinutes", 30);
        payload.put("delayReason", "Weather");
        payload.put("newDepartureTime", List.of(2026, 10, 27, 16, 20, 0));

        notificationService.processEventWithPdf(payload);

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(saved.capture());
        assertTrue(saved.getValue().getMessage().contains("27 Oct 2026"),
                "advisory should show the revised departure");
        assertTrue(saved.getValue().getMessage().contains("Weather"));
    }

    @Test
    @DisplayName("getAllNotifications - Returns list of all notifications")
    void testGetAllNotifications() {
        when(notificationRepository.findAll()).thenReturn(Arrays.asList(sampleNotification));

        List<NotificationResponse> list = notificationService.getAllNotifications();

        assertNotNull(list);
        assertEquals(1, list.size());
        assertEquals("Booking Confirmed - SW-101", list.get(0).getSubject());
    }

    @Test
    @DisplayName("getNotificationById - Success returns NotificationResponse")
    void testGetNotificationById_Success() {
        when(notificationRepository.findById(1L)).thenReturn(Optional.of(sampleNotification));

        NotificationResponse response = notificationService.getNotificationById(1L);

        assertNotNull(response);
        assertEquals(1L, response.getId());
    }

    @Test
    @DisplayName("getNotificationById - Not found throws ResourceNotFoundException")
    void testGetNotificationById_NotFound() {
        when(notificationRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> notificationService.getNotificationById(99L));
    }

    @Test
    @DisplayName("getNotificationsByUserId - Returns notifications for user")
    void testGetNotificationsByUserId() {
        when(notificationRepository.findByUserId(100L)).thenReturn(Arrays.asList(sampleNotification));

        List<NotificationResponse> list = notificationService.getNotificationsByUserId(100L);

        assertNotNull(list);
        assertEquals(1, list.size());
    }

    @Test
    @DisplayName("getNotificationsByBookingId - Returns notifications for booking")
    void testGetNotificationsByBookingId() {
        when(notificationRepository.findByBookingId(10L)).thenReturn(Arrays.asList(sampleNotification));

        List<NotificationResponse> list = notificationService.getNotificationsByBookingId(10L);

        assertNotNull(list);
        assertEquals(1, list.size());
    }
}
