package com.flight.payment.service;

import com.flight.payment.client.BookingServiceClient;
import com.flight.payment.client.BookingSummary;
import com.flight.payment.dto.PaymentProcessRequest;
import com.flight.payment.dto.PaymentRequest;
import com.flight.payment.dto.PaymentResponse;
import com.flight.payment.entity.Payment;
import com.flight.payment.exception.BookingServiceUnavailableException;
import com.flight.payment.exception.InvalidPaymentException;
import com.flight.payment.exception.PaymentFailedException;
import com.flight.payment.exception.ResourceNotFoundException;
import com.flight.payment.exception.UnauthorizedPaymentException;
import com.flight.payment.messaging.PaymentEventPublisher;
import com.flight.payment.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private PaymentEventPublisher paymentEventPublisher;

    @Mock
    private BookingServiceClient bookingServiceClient;

    @InjectMocks
    private PaymentServiceImpl paymentService;

    private Payment samplePayment;

    @BeforeEach
    void setUp() {
        samplePayment = new Payment();
        samplePayment.setId(1L);
        samplePayment.setPaymentReference("PAY-12345678");
        samplePayment.setBookingId(101L);
        samplePayment.setUserId(50L);
        samplePayment.setAmount(new BigDecimal("5000.00"));
        samplePayment.setCurrency("INR");
        samplePayment.setPaymentMethod("CARD");
        samplePayment.setPaymentStatus("INITIATED");
        samplePayment.setTransactionDate(LocalDateTime.now());
    }

    private BookingSummary bookingSummary(Long id, Long userId, BigDecimal fare, BigDecimal total) {
        BookingSummary booking = new BookingSummary();
        booking.setId(id);
        booking.setUserId(userId);
        booking.setBookingReference("BK-ABC12345");
        booking.setFareAmount(fare);
        booking.setTotalAmount(total);
        booking.setBookingStatus("PENDING");
        booking.setPaymentStatus("PENDING");
        return booking;
    }

    private BookingSummary paySampleBooking() {
        return bookingSummary(101L, 50L, new BigDecimal("5000.00"), new BigDecimal("5000.00"));
    }

    @Test
    @DisplayName("createPayment - Success creates initiated payment")
    void testCreatePayment_Success() {
        PaymentRequest request = new PaymentRequest(101L, 50L, new BigDecimal("5000.00"), "INR", "CARD");

        when(paymentRepository.save(any(Payment.class))).thenReturn(samplePayment);

        PaymentResponse response = paymentService.createPayment(request);

        assertNotNull(response);
        assertEquals("PAY-12345678", response.getPaymentReference());
        assertEquals("INITIATED", response.getPaymentStatus());
        verify(paymentRepository, times(1)).save(any(Payment.class));
    }

    @Test
    @DisplayName("createPayment - Negative or zero amount throws InvalidPaymentException")
    void testCreatePayment_InvalidAmount() {
        PaymentRequest request = new PaymentRequest(101L, 50L, BigDecimal.ZERO, "INR", "CARD");

        assertThrows(InvalidPaymentException.class, () -> paymentService.createPayment(request));
        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    @DisplayName("getAllPayments - Returns list of all payments")
    void testGetAllPayments() {
        when(paymentRepository.findAll()).thenReturn(Arrays.asList(samplePayment));

        List<PaymentResponse> list = paymentService.getAllPayments();

        assertNotNull(list);
        assertEquals(1, list.size());
        assertEquals("PAY-12345678", list.get(0).getPaymentReference());
    }

    @Test
    @DisplayName("getPaymentById - Success returns PaymentResponse")
    void testGetPaymentById_Success() {
        when(paymentRepository.findById(1L)).thenReturn(Optional.of(samplePayment));

        PaymentResponse response = paymentService.getPaymentById(1L);

        assertNotNull(response);
        assertEquals(1L, response.getId());
    }

    @Test
    @DisplayName("getPaymentById - Not found throws ResourceNotFoundException")
    void testGetPaymentById_NotFound() {
        when(paymentRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> paymentService.getPaymentById(99L));
    }

    @Test
    @DisplayName("getPaymentByBookingId - Returns payment for booking")
    void testGetPaymentByBookingId_Success() {
        when(paymentRepository.findByBookingId(101L)).thenReturn(Optional.of(samplePayment));

        PaymentResponse response = paymentService.getPaymentByBookingId(101L);

        assertNotNull(response);
        assertEquals(101L, response.getBookingId());
    }

    @Test
    @DisplayName("getPaymentByReference - Success returns payment")
    void testGetPaymentByReference_Success() {
        when(paymentRepository.findByPaymentReference("PAY-12345678")).thenReturn(Optional.of(samplePayment));

        PaymentResponse response = paymentService.getPaymentByReference("PAY-12345678");

        assertNotNull(response);
        assertEquals("PAY-12345678", response.getPaymentReference());
    }

    @Test
    @DisplayName("processDirectPayment - Valid payment is charged, persisted as SUCCESS, confirmed and published")
    void testProcessDirectPayment_Success() {
        PaymentRequest request = new PaymentRequest(101L, 50L, new BigDecimal("5000.00"), "INR", "UPI");

        when(bookingServiceClient.fetchBooking(101L)).thenReturn(paySampleBooking());
        when(paymentRepository.findByBookingId(101L)).thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> {
            Payment saved = invocation.getArgument(0);
            saved.setId(25L);
            return saved;
        });

        PaymentResponse response = paymentService.processDirectPayment(request);

        assertNotNull(response);
        assertEquals("SUCCESS", response.getPaymentStatus());
        assertEquals(0, new BigDecimal("5000.00").compareTo(response.getAmount()));
        verify(paymentRepository, times(1)).save(any(Payment.class));
        verify(bookingServiceClient, times(1)).confirmBooking(101L, 25L);
        verify(paymentEventPublisher, times(1)).publishPaymentSuccess(any());
    }

    @Test
    @DisplayName("processDirectPayment - Client-tampered amount is ignored in favour of the server total")
    void testProcessDirectPayment_ClientTamperedAmountIsIgnored() {
        PaymentRequest request = new PaymentRequest(101L, 50L, new BigDecimal("1.00"), "INR", "UPI");

        when(bookingServiceClient.fetchBooking(101L)).thenReturn(paySampleBooking());
        when(paymentRepository.findByBookingId(101L)).thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PaymentResponse response = paymentService.processDirectPayment(request);

        assertEquals(0, new BigDecimal("5000.00").compareTo(response.getAmount()),
                "payment must be recorded for the server-calculated amount, not the client amount");
    }

    @Test
    @DisplayName("processDirectPayment - Server total includes meal charges")
    void testProcessDirectPayment_UsesServerTotalIncludingMeals() {
        PaymentRequest request = new PaymentRequest(101L, 50L, new BigDecimal("5000.00"), "INR", "UPI");

        when(bookingServiceClient.fetchBooking(101L))
                .thenReturn(bookingSummary(101L, 50L, new BigDecimal("5000.00"), new BigDecimal("5500.00")));
        when(paymentRepository.findByBookingId(101L)).thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PaymentResponse response = paymentService.processDirectPayment(request);

        assertEquals(0, new BigDecimal("5500.00").compareTo(response.getAmount()));
    }

    @Test
    @DisplayName("processDirectPayment - A user cannot pay for another user's booking")
    void testProcessDirectPayment_RejectsBookingOwnedByAnotherUser() {
        PaymentRequest request = new PaymentRequest(101L, 999L, new BigDecimal("5000.00"), "INR", "UPI");

        when(bookingServiceClient.fetchBooking(101L)).thenReturn(paySampleBooking());

        assertThrows(UnauthorizedPaymentException.class, () -> paymentService.processDirectPayment(request));
        verify(paymentRepository, never()).save(any(Payment.class));
        verify(bookingServiceClient, never()).confirmBooking(anyLong(), anyLong());
    }

    @Test
    @DisplayName("processDirectPayment - Unknown booking is rejected before any charge")
    void testProcessDirectPayment_RejectsUnknownBooking() {
        PaymentRequest request = new PaymentRequest(404L, 50L, new BigDecimal("5000.00"), "INR", "UPI");

        when(bookingServiceClient.fetchBooking(404L)).thenReturn(null);

        assertThrows(ResourceNotFoundException.class, () -> paymentService.processDirectPayment(request));
        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    @DisplayName("processDirectPayment - Fails closed when the booking cannot be verified")
    void testProcessDirectPayment_FailsClosedWhenBookingServiceUnavailable() {
        PaymentRequest request = new PaymentRequest(101L, 50L, new BigDecimal("5000.00"), "INR", "UPI");

        when(bookingServiceClient.fetchBooking(101L))
                .thenThrow(new BookingServiceUnavailableException("booking-service down"));

        assertThrows(BookingServiceUnavailableException.class, () -> paymentService.processDirectPayment(request));
        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    @DisplayName("processDirectPayment - Cancelled bookings cannot be paid")
    void testProcessDirectPayment_RejectsCancelledBooking() {
        PaymentRequest request = new PaymentRequest(101L, 50L, new BigDecimal("5000.00"), "INR", "UPI");
        BookingSummary cancelled = paySampleBooking();
        cancelled.setBookingStatus("CANCELLED");

        when(bookingServiceClient.fetchBooking(101L)).thenReturn(cancelled);

        assertThrows(InvalidPaymentException.class, () -> paymentService.processDirectPayment(request));
        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    @DisplayName("processDirectPayment - Repeated request returns the existing payment without charging again")
    void testProcessDirectPayment_IsIdempotentForSuccessfulPayments() {
        PaymentRequest request = new PaymentRequest(101L, 50L, new BigDecimal("5000.00"), "INR", "UPI");
        samplePayment.setPaymentStatus("SUCCESS");

        when(bookingServiceClient.fetchBooking(101L)).thenReturn(paySampleBooking());
        when(paymentRepository.findByBookingId(101L)).thenReturn(Optional.of(samplePayment));

        PaymentResponse response = paymentService.processDirectPayment(request);

        assertEquals("PAY-12345678", response.getPaymentReference());
        assertEquals("SUCCESS", response.getPaymentStatus());
        verify(paymentRepository, never()).save(any(Payment.class));
        verify(paymentEventPublisher, never()).publishPaymentSuccess(any());
    }

    @Test
    @DisplayName("processDirectPayment - Retrying after a failure reuses the payment row (one row per booking)")
    void testProcessDirectPayment_RetryReusesFailedPaymentRow() {
        PaymentRequest request = new PaymentRequest(101L, 50L, new BigDecimal("5000.00"), "INR", "UPI");
        samplePayment.setPaymentStatus("FAILED");

        when(bookingServiceClient.fetchBooking(101L)).thenReturn(paySampleBooking());
        when(paymentRepository.findByBookingId(101L)).thenReturn(Optional.of(samplePayment));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PaymentResponse response = paymentService.processDirectPayment(request);

        assertEquals("SUCCESS", response.getPaymentStatus());
        assertEquals("PAY-12345678", response.getPaymentReference(), "reference must be preserved on retry");
        verify(paymentRepository, times(1)).save(any(Payment.class));
    }

    @Test
    @DisplayName("processDirectPayment - A booking-confirmation failure does not undo a successful payment")
    void testProcessDirectPayment_ConfirmationFailureDoesNotFailPayment() {
        PaymentRequest request = new PaymentRequest(101L, 50L, new BigDecimal("5000.00"), "INR", "UPI");

        when(bookingServiceClient.fetchBooking(101L)).thenReturn(paySampleBooking());
        when(paymentRepository.findByBookingId(101L)).thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> {
            Payment saved = invocation.getArgument(0);
            saved.setId(25L);
            return saved;
        });
        when(bookingServiceClient.confirmBooking(101L, 25L)).thenReturn(false);

        PaymentResponse response = paymentService.processDirectPayment(request);

        assertEquals("SUCCESS", response.getPaymentStatus());
        verify(paymentEventPublisher, times(1)).publishPaymentSuccess(any());
    }

    @Test
    @DisplayName("processPayment - Success marks status SUCCESS and confirms the booking afterwards")
    void testProcessPayment_Success() {
        PaymentProcessRequest request = new PaymentProcessRequest();
        request.setSimulatedStatus("SUCCESS");

        when(paymentRepository.findById(1L)).thenReturn(Optional.of(samplePayment));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PaymentResponse response = paymentService.processPayment(1L, request);

        assertNotNull(response);
        assertEquals("SUCCESS", response.getPaymentStatus());
        verify(paymentEventPublisher, times(1)).publishPaymentSuccess(any());
        verify(bookingServiceClient, times(1)).confirmBooking(101L, 1L);
    }

    @Test
    @DisplayName("processPayment - Simulated failure throws PaymentFailedException and never confirms the booking")
    void testProcessPayment_Failure() {
        PaymentProcessRequest request = new PaymentProcessRequest();
        request.setSimulatedStatus("FAILED");
        request.setFailureReason("Insufficient balance");

        when(paymentRepository.findById(1L)).thenReturn(Optional.of(samplePayment));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThrows(PaymentFailedException.class, () -> paymentService.processPayment(1L, request));
        assertEquals("FAILED", samplePayment.getPaymentStatus());
        verify(paymentEventPublisher, times(1)).publishPaymentFailed(any());
        verify(bookingServiceClient, never()).confirmBooking(anyLong(), anyLong());
        verify(paymentEventPublisher, never()).publishPaymentSuccess(any());
    }

    @Test
    @DisplayName("processPayment - A successful payment cannot be demoted to FAILED by a late callback")
    void testProcessPayment_CannotDemoteSuccessfulPayment() {
        PaymentProcessRequest request = new PaymentProcessRequest();
        request.setSimulatedStatus("FAILED");
        samplePayment.setPaymentStatus("SUCCESS");

        when(paymentRepository.findById(1L)).thenReturn(Optional.of(samplePayment));

        assertThrows(InvalidPaymentException.class, () -> paymentService.processPayment(1L, request));
        assertEquals("SUCCESS", samplePayment.getPaymentStatus());
        verify(paymentRepository, never()).save(any(Payment.class));
        verify(paymentEventPublisher, never()).publishPaymentFailed(any());
        verify(bookingServiceClient, never()).confirmBooking(anyLong(), anyLong());
    }

    @Test
    @DisplayName("refundPayment - Updates status to REFUNDED and publishes event")
    void testRefundPayment_Success() {
        samplePayment.setPaymentStatus("SUCCESS");

        when(paymentRepository.findById(1L)).thenReturn(Optional.of(samplePayment));
        when(paymentRepository.save(any(Payment.class))).thenReturn(samplePayment);

        PaymentResponse response = paymentService.refundPayment(1L);

        assertNotNull(response);
        assertEquals("REFUNDED", samplePayment.getPaymentStatus());
        verify(paymentEventPublisher, times(1)).publishPaymentRefunded(any());
    }

    @Test
    @DisplayName("refundPayment - Already refunded throws InvalidPaymentException")
    void testRefundPayment_AlreadyRefunded() {
        samplePayment.setPaymentStatus("REFUNDED");

        when(paymentRepository.findById(1L)).thenReturn(Optional.of(samplePayment));

        assertThrows(InvalidPaymentException.class, () -> paymentService.refundPayment(1L));
        verify(paymentRepository, never()).save(any(Payment.class));
    }
}
