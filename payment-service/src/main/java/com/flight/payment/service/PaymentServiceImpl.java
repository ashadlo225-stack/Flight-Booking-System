package com.flight.payment.service;

import com.flight.payment.client.BookingServiceClient;
import com.flight.payment.client.BookingSummary;
import com.flight.payment.dto.PaymentProcessRequest;
import com.flight.payment.dto.PaymentRequest;
import com.flight.payment.dto.PaymentResponse;
import com.flight.payment.entity.Payment;
import com.flight.payment.exception.InvalidPaymentException;
import com.flight.payment.exception.UnauthorizedPaymentException;
import com.flight.payment.exception.PaymentFailedException;
import com.flight.payment.exception.ResourceNotFoundException;
import com.flight.payment.messaging.PaymentEventPublisher;
import com.flight.payment.messaging.PaymentFailedEvent;
import com.flight.payment.messaging.PaymentRefundedEvent;
import com.flight.payment.messaging.PaymentSuccessfulEvent;
import com.flight.payment.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class PaymentServiceImpl implements PaymentService {

    private static final Logger logger = LoggerFactory.getLogger(PaymentServiceImpl.class);

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private PaymentEventPublisher paymentEventPublisher;

    @Autowired
    private BookingServiceClient bookingServiceClient;

    @Override
    public PaymentResponse createPayment(PaymentRequest request) {
        logger.info("Creating payment for booking id: {}", request.getBookingId());

        if (request.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidPaymentException("Payment amount must be greater than zero");
        }

        String reference = "PAY-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        Payment payment = new Payment();
        payment.setPaymentReference(reference);
        payment.setBookingId(request.getBookingId());
        payment.setUserId(request.getUserId());
        payment.setAmount(request.getAmount());
        payment.setCurrency(request.getCurrency() != null ? request.getCurrency().toUpperCase() : "INR");
        payment.setPaymentMethod(request.getPaymentMethod().toUpperCase());
        payment.setPaymentStatus("INITIATED");
        payment.setTransactionDate(LocalDateTime.now());

        Payment savedPayment = paymentRepository.save(payment);
        return mapToPaymentResponse(savedPayment);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PaymentResponse> getAllPayments() {
        return paymentRepository.findAll().stream()
                .map(this::mapToPaymentResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentResponse getPaymentById(Long id) {
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + id));
        return mapToPaymentResponse(payment);
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentResponse getPaymentByBookingId(Long bookingId) {
        Payment payment = paymentRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found for booking id: " + bookingId));
        return mapToPaymentResponse(payment);
    }

    /**
     * Charges a booking.
     *
     * <p>The booking is the source of truth: ownership, booking state and the payable
     * amount are all read from booking-service, and the amount supplied by the browser is
     * never trusted. A booking is charged at most once, and it is confirmed only after the
     * payment has been recorded as successful.</p>
     *
     * <p>No database transaction spans the remote calls: the payment is committed first
     * and the booking confirmation / events are best-effort afterwards, so a slow or
     * unreachable dependency can never roll back a payment that was already taken.</p>
     */
    @Override
    public PaymentResponse processDirectPayment(PaymentRequest request) {
        logger.info("Processing direct payment for booking id: {}", request.getBookingId());

        if (request.getBookingId() == null || request.getBookingId() <= 0) {
            throw new InvalidPaymentException("A valid booking ID is required");
        }
        if (request.getAmount() == null || request.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidPaymentException("Payment amount must be greater than zero");
        }

        // 1. Pull the authoritative booking state (fails closed when booking-service is down).
        BookingSummary booking = bookingServiceClient.fetchBooking(request.getBookingId());
        if (booking == null) {
            throw new ResourceNotFoundException("Booking not found with id: " + request.getBookingId());
        }

        // 2. The payer must own the booking.
        if (booking.getUserId() == null || request.getUserId() == null
                || !booking.getUserId().equals(request.getUserId())) {
            throw new UnauthorizedPaymentException(
                    "Booking " + request.getBookingId() + " does not belong to user " + request.getUserId());
        }

        // 3. Cancelled bookings cannot be paid.
        if ("CANCELLED".equalsIgnoreCase(booking.getBookingStatus())) {
            throw new InvalidPaymentException(
                    "Booking " + booking.getBookingReference() + " is cancelled and cannot be paid");
        }

        // 4. The server calculates what is payable; a mismatching client amount is ignored.
        BigDecimal serverAmount = booking.payableAmount();
        if (serverAmount == null || serverAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidPaymentException(
                    "Booking " + booking.getBookingReference() + " has no payable amount");
        }
        if (request.getAmount().compareTo(serverAmount) != 0) {
            logger.warn("Client-supplied amount {} for booking {} ignored; charging server-calculated amount {}",
                    request.getAmount(), booking.getBookingReference(), serverAmount);
        }

        // 5. Idempotency: an already successful payment is returned instead of charging twice.
        Optional<Payment> existingPayment = paymentRepository.findByBookingId(booking.getId());
        if (existingPayment.isPresent() && "SUCCESS".equalsIgnoreCase(existingPayment.get().getPaymentStatus())) {
            logger.info("Duplicate payment request for booking {} - returning existing payment {}",
                    booking.getId(), existingPayment.get().getPaymentReference());
            return mapToPaymentResponse(existingPayment.get());
        }

        Payment payment = existingPayment.orElseGet(Payment::new);
        if (payment.getPaymentReference() == null || payment.getPaymentReference().isBlank()) {
            payment.setPaymentReference("PAY-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        }
        payment.setBookingId(booking.getId());
        payment.setUserId(booking.getUserId());
        payment.setAmount(serverAmount);
        payment.setCurrency(request.getCurrency() != null ? request.getCurrency().toUpperCase()
                : (payment.getCurrency() != null ? payment.getCurrency() : "INR"));
        payment.setPaymentMethod(request.getPaymentMethod() != null ? request.getPaymentMethod().toUpperCase() : "CARD");
        payment.setPaymentStatus("SUCCESS");
        payment.setTransactionDate(LocalDateTime.now());

        Payment savedPayment = paymentRepository.save(payment);

        // 6. Verify-and-confirm phase: outside any transaction, and never able to undo
        //    an already committed successful payment.
        confirmBookingSafely(savedPayment);
        publishPaymentSuccessSafely(savedPayment);

        return mapToPaymentResponse(savedPayment);
    }

    private void confirmBookingSafely(Payment payment) {
        boolean confirmed = bookingServiceClient.confirmBooking(payment.getBookingId(), payment.getId());
        if (confirmed) {
            logger.info("Booking {} confirmed with paymentId {}", payment.getBookingId(), payment.getId());
        } else {
            logger.warn("Payment {} is SUCCESS but booking {} was not confirmed synchronously; "
                            + "the PaymentSuccessfulEvent consumer will retry the confirmation",
                    payment.getPaymentReference(), payment.getBookingId());
        }
    }

    private void publishPaymentSuccessSafely(Payment payment) {
        try {
            PaymentSuccessfulEvent event = new PaymentSuccessfulEvent(
                    payment.getId(),
                    payment.getPaymentReference(),
                    payment.getBookingId(),
                    payment.getUserId(),
                    payment.getAmount(),
                    payment.getCurrency(),
                    payment.getPaymentMethod()
            );
            applyBookingDetails(event, fetchBookingSafely(payment.getBookingId()));
            paymentEventPublisher.publishPaymentSuccess(event);
        } catch (Exception e) {
            logger.warn("Failed to publish PaymentSuccessfulEvent: {}", e.getMessage());
        }
    }

    private void publishPaymentFailedSafely(Payment payment, String reason) {
        try {
            PaymentFailedEvent event = new PaymentFailedEvent(
                    payment.getId(),
                    payment.getPaymentReference(),
                    payment.getBookingId(),
                    payment.getUserId(),
                    payment.getAmount(),
                    reason
            );
            applyBookingDetails(event, fetchBookingSafely(payment.getBookingId()));
            paymentEventPublisher.publishPaymentFailed(event);
        } catch (Exception e) {
            logger.warn("Failed to publish PaymentFailedEvent: {}", e.getMessage());
        }
    }

    private void publishRefundSafely(Payment payment) {
        try {
            PaymentRefundedEvent event = new PaymentRefundedEvent(
                    payment.getId(),
                    payment.getPaymentReference(),
                    payment.getBookingId(),
                    payment.getUserId(),
                    payment.getAmount()
            );
            applyBookingDetails(event, fetchBookingSafely(payment.getBookingId()));
            paymentEventPublisher.publishPaymentRefunded(event);
        } catch (Exception e) {
            logger.warn("Failed to publish PaymentRefundedEvent: {}", e.getMessage());
        }
    }

    private BookingSummary fetchBookingSafely(Long bookingId) {
        if (bookingId == null) {
            return null;
        }
        try {
            return bookingServiceClient.fetchBooking(bookingId);
        } catch (Exception e) {
            logger.warn("Could not load booking {} for notification details: {}", bookingId, e.getMessage());
            return null;
        }
    }

    private void applyBookingDetails(PaymentSuccessfulEvent event, BookingSummary booking) {
        if (booking == null) return;
        event.setBookingReference(booking.getBookingReference());
        event.setPassengerName(booking.getPassengerName());
        event.setPassengerEmail(booking.getPassengerEmail());
        event.setSeatNumber(booking.getSeatNumber());
        event.setFlightNumber(booking.getFlightNumber());
        event.setSource(booking.getSource());
        event.setDestination(booking.getDestination());
        event.setDepartureDate(booking.getDepartureDate());
        event.setDepartureTime(booking.getDepartureTime());
    }

    private void applyBookingDetails(PaymentFailedEvent event, BookingSummary booking) {
        if (booking == null) return;
        event.setBookingReference(booking.getBookingReference());
        event.setPassengerName(booking.getPassengerName());
        event.setPassengerEmail(booking.getPassengerEmail());
        event.setFlightNumber(booking.getFlightNumber());
    }

    private void applyBookingDetails(PaymentRefundedEvent event, BookingSummary booking) {
        if (booking == null) return;
        event.setBookingReference(booking.getBookingReference());
        event.setPassengerName(booking.getPassengerName());
        event.setPassengerEmail(booking.getPassengerEmail());
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentResponse getPaymentByReference(String reference) {
        if (reference == null || reference.trim().isEmpty()) {
            throw new ResourceNotFoundException("Payment reference is required");
        }
        String cleanRef = reference.trim();
        Payment payment = paymentRepository.findByPaymentReference(cleanRef)
                .orElseGet(() -> {
                    try {
                        Long id = Long.parseLong(cleanRef);
                        return paymentRepository.findById(id).orElse(null);
                    } catch (NumberFormatException ignored) {}
                    return null;
                });

        if (payment == null) {
            throw new ResourceNotFoundException("Payment not found with reference: " + reference);
        }
        return mapToPaymentResponse(payment);
    }

    @Override
    public PaymentResponse refundPaymentByReference(String reference) {
        PaymentResponse existing = getPaymentByReference(reference);
        return refundPayment(existing.getId());
    }

    @Override
    public PaymentResponse processPayment(Long id, PaymentProcessRequest request) {
        logger.info("Processing simulated payment for id: {}", id);

        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + id));

        boolean isSuccess = request == null || request.getSimulatedStatus() == null ||
                "SUCCESS".equalsIgnoreCase(request.getSimulatedStatus());

        payment.setTransactionDate(LocalDateTime.now());

        if (isSuccess) {
            payment.setPaymentStatus("SUCCESS");
            Payment saved = paymentRepository.save(payment);

            // Committed first, then verified downstream - same ordering as processDirectPayment.
            confirmBookingSafely(saved);
            publishPaymentSuccessSafely(saved);

            return mapToPaymentResponse(saved);
        } else {
            // A successful payment can only be refunded, never demoted by a late/duplicate
            // failure callback.
            if ("SUCCESS".equalsIgnoreCase(payment.getPaymentStatus())) {
                throw new InvalidPaymentException(
                        "Payment " + payment.getPaymentReference() + " is already successful and cannot be marked failed");
            }

            payment.setPaymentStatus("FAILED");
            Payment saved = paymentRepository.save(payment);

            String reason = (request != null && request.getFailureReason() != null)
                    ? request.getFailureReason()
                    : "Simulated payment failure (insufficient funds / bank declined)";

            publishPaymentFailedSafely(saved, reason);

            throw new PaymentFailedException("Payment processing failed: " + reason);
        }
    }

    @Override
    public PaymentResponse refundPayment(Long id) {
        logger.info("Refunding payment id: {}", id);
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + id));

        if ("REFUNDED".equalsIgnoreCase(payment.getPaymentStatus())) {
            throw new InvalidPaymentException("Payment is already refunded");
        }

        payment.setPaymentStatus("REFUNDED");
        Payment updated = paymentRepository.save(payment);

        publishRefundSafely(updated);

        return mapToPaymentResponse(updated);
    }

    
    @Override
    public PaymentResponse cancelPayment(Long id) {
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + id));

        payment.setPaymentStatus("CANCELLED");
        Payment updated = paymentRepository.save(payment);
        return mapToPaymentResponse(updated);
    }

    @Override
    public void handleBookingCancelled(Long bookingId) {
        paymentRepository.findByBookingId(bookingId).ifPresent(payment -> {
            if ("SUCCESS".equalsIgnoreCase(payment.getPaymentStatus())) {
                logger.info("Auto-refunding payment {} for cancelled booking {}", payment.getId(), bookingId);
                payment.setPaymentStatus("REFUNDED");
                Payment updated = paymentRepository.save(payment);

                publishRefundSafely(updated);
            }
        });
    }

    private PaymentResponse mapToPaymentResponse(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getPaymentReference(),
                payment.getBookingId(),
                payment.getUserId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getPaymentMethod(),
                payment.getPaymentStatus(),
                payment.getTransactionDate(),
                payment.getCreatedAt(),
                payment.getUpdatedAt()
        );
    }
}
