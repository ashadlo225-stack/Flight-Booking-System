package com.flight.payment.client;

import com.flight.payment.exception.BookingServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/**
 * Synchronous access to booking-service. All calls go through Eureka
 * (lb://BOOKING-SERVICE) so no host or port is hardcoded.
 */
@Component
public class BookingServiceClient {

    private static final Logger logger = LoggerFactory.getLogger(BookingServiceClient.class);

    private static final String BOOKING_SERVICE_BASE_URL = "lb://BOOKING-SERVICE/api/bookings";

    private final RestTemplate restTemplate;

    public BookingServiceClient(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    /**
     * @return the booking, or {@code null} when booking-service answers 404.
     * @throws BookingServiceUnavailableException when booking-service cannot be reached,
     *         so the caller can fail the payment instead of charging an unverified amount.
     */
    public BookingSummary fetchBooking(Long bookingId) {
        try {
            return restTemplate.getForObject(
                    BOOKING_SERVICE_BASE_URL + "/{id}", BookingSummary.class, bookingId);
        } catch (HttpClientErrorException.NotFound e) {
            logger.warn("Booking {} was not found in booking-service", bookingId);
            return null;
        } catch (RestClientException e) {
            logger.error("Could not verify booking {} with booking-service: {}", bookingId, e.getMessage());
            throw new BookingServiceUnavailableException(
                    "Unable to verify booking " + bookingId + " with the booking service");
        }
    }

    /**
     * Marks the booking CONFIRMED after a verified successful payment.
     *
     * @return true when booking-service accepted the confirmation.
     */
    public boolean confirmBooking(Long bookingId, Long paymentId) {
        try {
            restTemplate.postForEntity(
                    BOOKING_SERVICE_BASE_URL + "/{id}/confirm?paymentId={paymentId}",
                    null, Void.class, bookingId, paymentId);
            return true;
        } catch (Exception e) {
            logger.warn("Booking {} could not be confirmed synchronously after payment {}: {}",
                    bookingId, paymentId, e.getMessage());
            return false;
        }
    }
}
