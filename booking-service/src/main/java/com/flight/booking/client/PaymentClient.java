package com.flight.booking.client;

import com.flight.booking.dto.PaymentResponseDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

@FeignClient(name = "PAYMENT-SERVICE")
public interface PaymentClient {

    @GetMapping("/api/payments/booking/{bookingId}")
    PaymentResponseDto getPaymentByBookingId(@PathVariable("bookingId") Long bookingId);

    @PostMapping("/api/payments/{idOrRef}/refund")
    PaymentResponseDto refundPayment(@PathVariable("idOrRef") String idOrRef);
}
