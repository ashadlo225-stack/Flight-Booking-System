package com.flight.invoice.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.flight.invoice.config.RabbitMQConfig;
import com.flight.invoice.service.InvoiceService;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InvoiceEventListenerTest {

    @Mock
    private InvoiceService invoiceService;

    private InvoiceEventListener listener;
    private MessageConverter converter;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        converter = new RabbitMQConfig().jsonMessageConverter();
        listener = new InvoiceEventListener();
        ReflectionTestUtils.setField(listener, "invoiceService", invoiceService);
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
        PaymentSuccessfulEvent event = new PaymentSuccessfulEvent();
        event.setPaymentId(26L);
        event.setBookingId(37L);
        event.setUserId(19L);
        event.setAmount(new BigDecimal("5500.00"));

        Object payload = converter.fromMessage(
                message("com.flight.payment.messaging.PaymentSuccessfulEvent", event));

        assertInstanceOf(PaymentSuccessfulEvent.class, payload);
    }

    @Test
    @DisplayName("Converter resolves the booking service's cancellation class name")
    void converterResolvesForeignCancellationTypeId() throws Exception {
        BookingCancelledEvent event = new BookingCancelledEvent();
        event.setBookingId(37L);

        Object payload = converter.fromMessage(
                message("com.flight.booking.messaging.BookingCancelledEvent", event));

        assertInstanceOf(BookingCancelledEvent.class, payload);
    }

    @Test
    @DisplayName("An unmapped event class name is rejected instead of silently converted")
    void converterRejectsUnmappedTypeId() throws Exception {
        // Untrusted type ids are refused by the trusted-packages check.
        assertThrows(IllegalArgumentException.class, () -> converter.fromMessage(
                message("com.flight.somewhere.UnknownEvent", new PaymentSuccessfulEvent())));
    }

    @Test
    @DisplayName("A payment success event generates an invoice and never reaches the cancellation handler")
    void paymentSuccessHandlerGeneratesInvoice() {
        PaymentSuccessfulEvent event = new PaymentSuccessfulEvent();
        event.setPaymentId(26L);
        event.setBookingId(37L);
        event.setUserId(19L);
        event.setAmount(new BigDecimal("5500.00"));

        listener.handlePaymentSuccess(event);

        verify(invoiceService, times(1)).handlePaymentSuccess(26L, 37L, 19L, new BigDecimal("5500.00"));
        verify(invoiceService, never()).handleBookingCancelled(anyLong());
    }

    @Test
    @DisplayName("A cancellation event cancels the invoice and never generates one")
    void cancellationHandlerCancelsInvoice() {
        BookingCancelledEvent event = new BookingCancelledEvent();
        event.setBookingId(37L);

        listener.handleBookingCancelled(event);

        verify(invoiceService, times(1)).handleBookingCancelled(37L);
        verify(invoiceService, never()).handlePaymentSuccess(anyLong(), anyLong(), anyLong(), any());
    }

    @Test
    @DisplayName("Handler failures are logged and swallowed so the consumer keeps running")
    void handlerSwallowsServiceErrors() {
        doThrow(new IllegalStateException("db down")).when(invoiceService).handleBookingCancelled(any());
        BookingCancelledEvent event = new BookingCancelledEvent();
        event.setBookingId(37L);

        assertDoesNotThrow(() -> listener.handleBookingCancelled(event));
    }
}
