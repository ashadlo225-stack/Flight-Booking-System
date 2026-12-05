package com.flight.checkin.service;

import com.flight.checkin.dto.CheckInRequest;
import com.flight.checkin.dto.CheckInResponse;
import com.flight.checkin.dto.EligibilityResponse;
import com.flight.checkin.entity.CheckIn;
import com.flight.checkin.exception.InvalidCheckInException;
import com.flight.checkin.exception.ResourceNotFoundException;
import com.flight.checkin.integration.BookingDetails;
import com.flight.checkin.integration.BookingFlightService;
import com.flight.checkin.messaging.CheckInEventPublisher;
import com.flight.checkin.repository.CheckInRepository;
import com.flight.checkin.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CheckInServiceImplTest {

    @Mock
    private CheckInRepository checkInRepository;

    @Mock
    private BookingFlightService bookingFlightService;

    @Mock
    private CheckInEventPublisher checkInEventPublisher;

    @Mock
    private com.flight.checkin.client.BookingClient bookingClient;

    @InjectMocks
    private CheckInServiceImpl checkInService;

    private UserPrincipal customerPrincipal;
    private UserPrincipal adminPrincipal;
    private CheckIn sampleCheckIn;
    private BookingDetails sampleBooking;

    @BeforeEach
    void setUp() {
        customerPrincipal = new UserPrincipal(100L, "john@example.com", "ROLE_CUSTOMER", "John Doe");
        adminPrincipal = new UserPrincipal(1L, "admin@example.com", "ROLE_ADMIN", "Admin User");

        sampleCheckIn = new CheckIn();
        sampleCheckIn.setId(1L);
        sampleCheckIn.setCheckInReference("CHK-12345678");
        sampleCheckIn.setBookingId("BK-1001");
        sampleCheckIn.setPassengerId("PAX-1");
        sampleCheckIn.setFlightId("10");
        sampleCheckIn.setSeatNumber("14A");
        sampleCheckIn.setStatus("CHECKED_IN");
        sampleCheckIn.setCheckedInAt(LocalDateTime.now());
        sampleCheckIn.setBoardingPassId("BP-1001");
        sampleCheckIn.setCustomerEmail("john@example.com");

        sampleBooking = new BookingDetails(
                "BK-1001", "PAX-1", "John Doe", "10",
                "john@example.com", "CONFIRMED", "SUCCESS", "14A"
        );
    }

    private com.flight.checkin.dto.BookingDto booking(String status, String paymentStatus, Long flightId) {
        com.flight.checkin.dto.BookingDto dto = new com.flight.checkin.dto.BookingDto();
        dto.setId(10L);
        dto.setBookingReference("BK-1001");
        dto.setBookingStatus(status);
        dto.setPaymentStatus(paymentStatus);
        dto.setFlightId(flightId);
        dto.setUserId(100L);
        return dto;
    }

    @Test
    @DisplayName("getBoardingPass - rejects a pass once the booking is cancelled")
    void testGetBoardingPass_RejectsCancelledBooking() {
        sampleCheckIn.setBookingId("10");
        when(checkInRepository.findById(1L)).thenReturn(Optional.of(sampleCheckIn));
        when(bookingClient.getBookingById(10L)).thenReturn(booking("CANCELLED", "REFUNDED", 10L));

        assertThrows(com.flight.checkin.exception.InvalidCheckInException.class,
                () -> checkInService.getBoardingPass(1L, customerPrincipal));
    }

    @Test
    @DisplayName("getBoardingPass - rejects a pass for an unpaid booking")
    void testGetBoardingPass_RejectsUnpaidBooking() {
        sampleCheckIn.setBookingId("10");
        when(checkInRepository.findById(1L)).thenReturn(Optional.of(sampleCheckIn));
        when(bookingClient.getBookingById(10L)).thenReturn(booking("CONFIRMED", "PENDING", 10L));

        assertThrows(com.flight.checkin.exception.InvalidCheckInException.class,
                () -> checkInService.getBoardingPass(1L, customerPrincipal));
    }

    @Test
    @DisplayName("getBoardingPass - rejects a pass superseded by a reschedule")
    void testGetBoardingPass_RejectsSupersededPass() {
        sampleCheckIn.setBookingId("10");
        when(checkInRepository.findById(1L)).thenReturn(Optional.of(sampleCheckIn));
        // The booking now belongs to flight 20, but this pass was issued for flight 10.
        when(bookingClient.getBookingById(10L)).thenReturn(booking("CONFIRMED", "SUCCESS", 20L));

        assertThrows(com.flight.checkin.exception.InvalidCheckInException.class,
                () -> checkInService.getBoardingPass(1L, customerPrincipal));
    }

    @Test
    @DisplayName("getBoardingPass - returns the pass while the booking is confirmed and paid")
    void testGetBoardingPass_Valid() {
        sampleCheckIn.setBookingId("10");
        when(checkInRepository.findById(1L)).thenReturn(Optional.of(sampleCheckIn));
        when(bookingClient.getBookingById(10L)).thenReturn(booking("CONFIRMED", "SUCCESS", 10L));

        com.flight.checkin.dto.BoardingPassResponse pass = checkInService.getBoardingPass(1L, customerPrincipal);

        assertEquals("BP-1001", pass.getBoardingPassId());
        assertEquals("CHECKED_IN", pass.getStatus());
    }

    @Test
    @DisplayName("checkEligibility - Returns true when eligible")
    void testCheckEligibility_Eligible() {
        doNothing().when(bookingFlightService).validateEligibility(
                "BK-1001", "PAX-1", "10", "john@example.com", true);
        when(checkInRepository.existsByBookingIdAndPassengerIdAndStatus("BK-1001", "PAX-1", "CHECKED_IN"))
                .thenReturn(false);

        EligibilityResponse response = checkInService.checkEligibility("BK-1001", "PAX-1", "10", customerPrincipal);

        assertNotNull(response);
        assertTrue(response.isEligible());
        assertEquals("BK-1001", response.getBookingId());
    }

    @Test
    @DisplayName("checkEligibility - Returns false when already checked in")
    void testCheckEligibility_AlreadyCheckedIn() {
        doNothing().when(bookingFlightService).validateEligibility(
                "BK-1001", "PAX-1", "10", "john@example.com", true);
        when(checkInRepository.existsByBookingIdAndPassengerIdAndStatus("BK-1001", "PAX-1", "CHECKED_IN"))
                .thenReturn(true);

        EligibilityResponse response = checkInService.checkEligibility("BK-1001", "PAX-1", "10", customerPrincipal);

        assertNotNull(response);
        assertFalse(response.isEligible());
        assertTrue(response.getMessage().contains("already checked in"));
    }

    @Test
    @DisplayName("createCheckIn - Successfully creates check-in record")
    void testCreateCheckIn_Success() {
        CheckInRequest request = new CheckInRequest();
        request.setBookingId("BK-1001");
        request.setPassengerId("PAX-1");
        request.setFlightId("10");
        request.setSeatNumber("14A");
        request.setBaggageCount(1);
        request.setBaggageWeight(15.0);

        when(checkInRepository.findByBookingIdAndPassengerId("BK-1001", "PAX-1"))
                .thenReturn(Optional.empty());
        doNothing().when(bookingFlightService).validateEligibility(
                "BK-1001", "PAX-1", "10", "john@example.com", true);
        when(bookingFlightService.getBooking("BK-1001")).thenReturn(sampleBooking);
        when(checkInRepository.save(any(CheckIn.class))).thenReturn(sampleCheckIn);

        CheckInResponse response = checkInService.createCheckIn(request, customerPrincipal);

        assertNotNull(response);
        assertEquals("CHK-12345678", response.getCheckInReference());
        assertEquals("CHECKED_IN", response.getStatus());
        verify(checkInRepository, times(1)).save(any(CheckIn.class));
    }

    @Test
    @DisplayName("createCheckIn - Already checked in throws InvalidCheckInException")
    void testCreateCheckIn_AlreadyCheckedIn() {
        CheckInRequest request = new CheckInRequest();
        request.setBookingId("BK-1001");
        request.setPassengerId("PAX-1");

        when(checkInRepository.findByBookingIdAndPassengerId("BK-1001", "PAX-1"))
                .thenReturn(Optional.of(sampleCheckIn));

        assertThrows(InvalidCheckInException.class, () -> checkInService.createCheckIn(request, customerPrincipal));
        verify(checkInRepository, never()).save(any(CheckIn.class));
    }

    @Test
    @DisplayName("getCheckInById - Returns CheckInResponse for authorized owner")
    void testGetCheckInById_Success() {
        when(checkInRepository.findById(1L)).thenReturn(Optional.of(sampleCheckIn));

        CheckInResponse response = checkInService.getCheckInById(1L, customerPrincipal);

        assertNotNull(response);
        assertEquals(1L, response.getId());
        assertEquals("BK-1001", response.getBookingId());
    }

    @Test
    @DisplayName("getCheckInById - Throws ResourceNotFoundException when record not found")
    void testGetCheckInById_NotFound() {
        when(checkInRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> checkInService.getCheckInById(99L, customerPrincipal));
    }

    @Test
    @DisplayName("getCheckInByBookingId - Returns check-in record")
    void testGetCheckInByBookingId_Success() {
        when(checkInRepository.findByBookingId("BK-1001")).thenReturn(Optional.of(sampleCheckIn));

        CheckInResponse response = checkInService.getCheckInByBookingId("BK-1001", adminPrincipal);

        assertNotNull(response);
        assertEquals("BK-1001", response.getBookingId());
    }

    @Test
    @DisplayName("getCheckInByReference - Returns check-in record")
    void testGetCheckInByReference_Success() {
        when(checkInRepository.findByCheckInReference("CHK-12345678")).thenReturn(Optional.of(sampleCheckIn));

        CheckInResponse response = checkInService.getCheckInByReference("CHK-12345678", adminPrincipal);

        assertNotNull(response);
        assertEquals("CHK-12345678", response.getCheckInReference());
    }
}
