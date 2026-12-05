package com.flight.payment.controller;

import com.flight.payment.dto.PaymentProcessRequest;
import com.flight.payment.dto.PaymentRequest;
import com.flight.payment.dto.PaymentResponse;
import com.flight.payment.service.PaymentService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private static final Logger logger = LoggerFactory.getLogger(PaymentController.class);

    @Autowired
    private PaymentService paymentService;

    @PostMapping({"", "/process"})
    public ResponseEntity<PaymentResponse> createOrProcessPayment(@Valid @RequestBody PaymentRequest request) {
        logger.info("REST request to process payment for booking id: {}", request.getBookingId());
        PaymentResponse response = paymentService.processDirectPayment(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<PaymentResponse>> getAllPayments() {
        logger.info("REST request to get all payments");
        List<PaymentResponse> payments = paymentService.getAllPayments();
        return ResponseEntity.ok(payments);
    }

    @GetMapping("/{id}")
    public ResponseEntity<PaymentResponse> getPaymentById(@PathVariable("id") Long id) {
        logger.info("REST request to get payment id: {}", id);
        PaymentResponse payment = paymentService.getPaymentById(id);
        return ResponseEntity.ok(payment);
    }

    @GetMapping("/booking/{bookingId}")
    public ResponseEntity<PaymentResponse> getPaymentByBookingId(@PathVariable("bookingId") Long bookingId) {
        logger.info("REST request to get payment by booking id: {}", bookingId);
        PaymentResponse payment = paymentService.getPaymentByBookingId(bookingId);
        return ResponseEntity.ok(payment);
    }

    @GetMapping({"/reference/{reference}", "/ref/{reference}"})
    public ResponseEntity<PaymentResponse> getPaymentByReference(@PathVariable("reference") String reference) {
        logger.info("REST request to get payment by reference: {}", reference);
        PaymentResponse payment = paymentService.getPaymentByReference(reference);
        return ResponseEntity.ok(payment);
    }

    @RequestMapping(value = {"/{id}/process", "/process/{id}"}, method = {RequestMethod.POST, RequestMethod.PUT})
    public ResponseEntity<PaymentResponse> processPayment(
            @PathVariable("id") Long id,
            @RequestBody(required = false) PaymentProcessRequest request) {
        logger.info("REST request to process payment id: {}", id);
        PaymentResponse response = paymentService.processPayment(id, request);
        return ResponseEntity.ok(response);
    }

    @RequestMapping(value = {"/{idOrRef}/refund", "/refund/{idOrRef}"}, method = {RequestMethod.POST, RequestMethod.PUT})
    public ResponseEntity<PaymentResponse> refundPayment(@PathVariable("idOrRef") String idOrRef) {
        logger.info("REST request to refund payment: {}", idOrRef);
        PaymentResponse response;
        try {
            Long id = Long.parseLong(idOrRef);
            response = paymentService.refundPayment(id);
        } catch (NumberFormatException e) {
            response = paymentService.refundPaymentByReference(idOrRef);
        }
        return ResponseEntity.ok(response);
    }

    @RequestMapping(value = {"/{id}/cancel", "/cancel/{id}"}, method = {RequestMethod.POST, RequestMethod.PUT})
    public ResponseEntity<PaymentResponse> cancelPayment(@PathVariable("id") Long id) {
        logger.info("REST request to cancel payment id: {}", id);
        PaymentResponse response = paymentService.cancelPayment(id);
        return ResponseEntity.ok(response);
    }
}
