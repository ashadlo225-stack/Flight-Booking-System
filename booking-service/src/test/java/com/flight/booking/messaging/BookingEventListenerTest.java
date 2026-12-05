package com.flight.booking.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.flight.booking.config.RabbitMQConfig;
import com.flight.booking.service.BookingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.MessageConversionException;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingEventListenerTest {

    private static final String PAYMENT_SUCCESS_TYPE_ID = "com.flight.payment.messaging.PaymentSuccessfulEvent";
    private static final String PAYMENT_FAILED_TYPE_ID = "com.flight.payment.messaging.PaymentFailedEvent";
    private static final String CHECKIN_TYPE_ID = "com.flight.checkin.messaging.CheckInCompletedEvent";

    @Mock
    private BookingService bookingService;

    private BookingEventListener listener;
    private MessageConverter converter;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        converter = new RabbitMQConfig().jsonMessageConverter();
        listener = new BookingEventListener();
        ReflectionTestUtils.setField(listener, "bookingService", bookingService);
    }

    private Message message(String typeId, Object payload) throws Exception {
        MessageProperties properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setHeader("__TypeId__", typeId);
        return new Message(objectMapper.writeValueAsBytes(payload), properties);
    }

    @Test
    @DisplayName("Converter resolves the payment service's class name to the local event class")
    void converterResolvesForeignPaymentSuccessTypeId() throws Exception {
        PaymentSuccessfulEvent event = new PaymentSuccessfulEvent(
                26L, "PAY-1E9FF556", 37L, 19L, new BigDecimal("5500.00"), "INR", "UPI");

        Object payload = converter.fromMessage(message(PAYMENT_SUCCESS_TYPE_ID, event));

        // Before the mapping existed this threw
        // MessageConversionException: failed to resolve class name ... Class not found.
        assertInstanceOf(PaymentSuccessfulEvent.class, payload,
                "payment.success must deserialize into the success event, never the failure event");
        assertEquals(37L, ((PaymentSuccessfulEvent) payload).getBookingId());
    }

    @Test
    @DisplayName("Converter resolves the payment failure and check-in class names")
    void converterResolvesOtherForeignTypeIds() throws Exception {
        PaymentFailedEvent failed = new PaymentFailedEvent(
                26L, "PAY-1E9FF556", 37L, 19L, new BigDecimal("5500.00"), "Insufficient balance");
        assertInstanceOf(PaymentFailedEvent.class,
                converter.fromMessage(message(PAYMENT_FAILED_TYPE_ID, failed)));

        CheckInCompletedEvent checkIn = new CheckInCompletedEvent();
        checkIn.setBookingId(37L);
        assertInstanceOf(CheckInCompletedEvent.class,
                converter.fromMessage(message(CHECKIN_TYPE_ID, checkIn)));
    }

    @Test
    @DisplayName("An unmapped event class name is rejected instead of silently converted")
    void converterRejectsUnmappedTypeId() throws Exception {
        Message message = message("com.flight.somewhere.UnknownEvent", new PaymentSuccessfulEvent());

        // Untrusted type ids are refused by the trusted-packages check, so an unmapped class
        // can never be deserialized into an event handler.
        assertThrows(IllegalArgumentException.class, () -> converter.fromMessage(message));
    }

    @Test
    @DisplayName("A payment success event confirms the booking and never reaches the failure handler")
    void paymentSuccessHandlerConfirmsBooking() {
        PaymentSuccessfulEvent event = new PaymentSuccessfulEvent(
                26L, "PAY-1E9FF556", 37L, 19L, new BigDecimal("5500.00"), "INR", "UPI");

        listener.handlePaymentSuccess(event);

        verify(bookingService, times(1)).handlePaymentSuccess(37L, 26L);
        verify(bookingService, never()).handlePaymentFailure(any(), any());
    }

    @Test
    @DisplayName("A payment failure event marks the booking failed")
    void paymentFailedHandlerMarksFailed() {
        PaymentFailedEvent event = new PaymentFailedEvent(
                26L, "PAY-1E9FF556", 37L, 19L, new BigDecimal("5500.00"), "Insufficient balance");

        listener.handlePaymentFailed(event);

        verify(bookingService, times(1)).handlePaymentFailure(37L, "Insufficient balance");
        verify(bookingService, never()).handlePaymentSuccess(any(), any());
    }

    @Test
    @DisplayName("A check-in event marks the booking checked in")
    void checkInHandlerMarksCheckedIn() {
        CheckInCompletedEvent event = new CheckInCompletedEvent();
        event.setBookingId(37L);

        listener.handleCheckInCompleted(event);

        verify(bookingService, times(1)).handleCheckInCompleted(37L);
    }

    @Test
    @DisplayName("Handler failures are logged and swallowed so the consumer keeps running")
    void handlerSwallowsServiceErrors() {
        doThrow(new IllegalStateException("db down")).when(bookingService).handleCheckInCompleted(any());
        CheckInCompletedEvent event = new CheckInCompletedEvent();
        event.setBookingId(37L);

        assertDoesNotThrow(() -> listener.handleCheckInCompleted(event));
    }

    @Test
    @DisplayName("Malformed payloads cannot be converted into an event")
    void malformedPayloadIsRejected() {
        MessageProperties properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setHeader("__TypeId__", PAYMENT_SUCCESS_TYPE_ID);
        Message message = new Message("not-json".getBytes(StandardCharsets.UTF_8), properties);

        assertThrows(MessageConversionException.class, () -> converter.fromMessage(message));
    }
}
