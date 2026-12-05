package com.flight.booking.service;

import com.flight.booking.client.FareClient;
import com.flight.booking.client.FlightClient;
import com.flight.booking.client.FlightMealClient;
import com.flight.booking.client.PaymentClient;
import com.flight.booking.client.SeatClient;
import com.flight.booking.dto.*;
import com.flight.booking.entity.Booking;
import com.flight.booking.entity.BookingPassenger;
import com.flight.booking.exception.FareUnavailableException;
import com.flight.booking.exception.FlightNotAvailableException;
import com.flight.booking.exception.InvalidBookingException;
import com.flight.booking.exception.ResourceNotFoundException;
import com.flight.booking.messaging.BookingEventPublisher;
import com.flight.booking.repository.BookingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingServiceImplTest {

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private FlightClient flightClient;

    @Mock
    private FareClient fareClient;

    @Mock
    private SeatClient seatClient;

    @Mock
    private FlightMealClient flightMealClient;

    @Mock
    private PaymentClient paymentClient;

    @Mock
    private BookingEventPublisher bookingEventPublisher;

    @InjectMocks
    private BookingServiceImpl bookingService;

    private FlightDto sampleFlight;
    private Booking sampleBooking;
    private BookingPassenger samplePassenger;

    @BeforeEach
    void setUp() {
        sampleFlight = new FlightDto();
        sampleFlight.setId(10L);
        sampleFlight.setFlightNumber("SW-101");
        sampleFlight.setAirline("SkyWings");
        sampleFlight.setSource("DEL");
        sampleFlight.setDestination("BOM");
        sampleFlight.setDepartureDate(LocalDate.now().plusDays(2));
        sampleFlight.setDepartureTime(LocalTime.of(10, 30));
        sampleFlight.setArrivalTime(LocalTime.of(12, 45));
        sampleFlight.setStatus("SCHEDULED");
        sampleFlight.setAvailableSeats(50);

        sampleBooking = new Booking();
        sampleBooking.setId(1L);
        sampleBooking.setBookingReference("BK-ABCD1234");
        sampleBooking.setUserId(100L);
        sampleBooking.setFlightId(10L);
        sampleBooking.setPassengerName("John Doe");
        sampleBooking.setPassengerEmail("john.doe@example.com");
        sampleBooking.setPassengerPhone("9876543210");
        sampleBooking.setSeatNumber("12A");
        sampleBooking.setFareAmount(new BigDecimal("5000.00"));
        sampleBooking.setBookingStatus("CONFIRMED");
        sampleBooking.setPaymentStatus("SUCCESS");
        sampleBooking.setCheckInStatus("NOT_CHECKED_IN");
        sampleBooking.setCancellationStatus("NONE");

        samplePassenger = new BookingPassenger();
        samplePassenger.setId(1L);
        samplePassenger.setFullName("John Doe");
        samplePassenger.setSeatNumber("12A");
        samplePassenger.setTravelClass("ECONOMY");
        samplePassenger.setFareAmount(new BigDecimal("5000.00"));
        samplePassenger.setTicketNumber("TKT-ABCD1234-01");
        samplePassenger.setPassengerStatus("ACTIVE");

        sampleBooking.addPassenger(samplePassenger);
    }

    private BookingRequest validSinglePassengerRequest() {
        BookingRequest request = new BookingRequest();
        request.setUserId(100L);
        request.setFlightId(10L);
        request.setPassengerName("John Doe");
        request.setPassengerEmail("john.doe@example.com");
        request.setPassengerPhone("9876543210");
        request.setSeatNumber("12A");
        request.setFareAmount(new BigDecimal("5000.00"));

        PassengerDto pDto = new PassengerDto();
        pDto.setFullName("John Doe");
        pDto.setSeatNumber("12A");
        pDto.setTravelClass("ECONOMY");
        pDto.setFareAmount(new BigDecimal("5000.00"));
        request.setPassengers(Collections.singletonList(pDto));
        return request;
    }

    @Test
    @DisplayName("createBooking - Success scenario with valid flight and passenger")
    void testCreateBooking_Success() {
        BookingRequest request = validSinglePassengerRequest();

        when(flightClient.getFlightById(10L)).thenReturn(sampleFlight);
        when(fareClient.getFaresByFlightId(10L)).thenReturn(economyFare("5000.00"));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));

        BookingResponse response = bookingService.createBooking(request);

        assertNotNull(response);
        assertTrue(response.getBookingReference().startsWith("BK-"));
        assertEquals(100L, response.getUserId());
        verify(bookingRepository, times(1)).save(any(Booking.class));
    }

    @Test
    @DisplayName("createBooking - Acquires an atomic seat hold before persisting the booking")
    void testCreateBooking_HoldsSelectedSeat() {
        BookingRequest request = validSinglePassengerRequest();
        SeatDto seat = new SeatDto();
        seat.setId(77L);
        seat.setFlightId(10L);
        seat.setSeatNumber("12A");
        seat.setStatus("AVAILABLE");

        when(flightClient.getFlightById(10L)).thenReturn(sampleFlight);
        when(fareClient.getFaresByFlightId(10L)).thenReturn(economyFare("5000.00"));
        when(seatClient.getSeatsByFlightId(10L)).thenReturn(List.of(seat));
        when(seatClient.holdSeat(anyLong(), any(SeatHoldRequestDto.class))).thenReturn(seat);
        when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));

        bookingService.createBooking(request);

        ArgumentCaptor<SeatHoldRequestDto> hold = ArgumentCaptor.forClass(SeatHoldRequestDto.class);
        verify(seatClient).holdSeat(eq(77L), hold.capture());
        assertEquals(100L, hold.getValue().getUserId());
        verify(seatClient, never()).bookSeat(anyLong(), any());
    }

    @Test
    @DisplayName("createBooking - A new booking starts PENDING and is not confirmed before payment")
    void testCreateBooking_StartsPendingAndUnpaid() {
        BookingRequest request = validSinglePassengerRequest();

        when(flightClient.getFlightById(10L)).thenReturn(sampleFlight);
        when(fareClient.getFaresByFlightId(10L)).thenReturn(economyFare("5000.00"));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));

        BookingResponse response = bookingService.createBooking(request);

        assertEquals("PENDING", response.getBookingStatus());
        assertEquals("PENDING", response.getPaymentStatus());
        // Seats must not be marked booked before the booking is actually paid for.
        verify(seatClient, never()).bookSeat(anyLong(), any());
    }

    @Test
    @DisplayName("createBooking - Populates the legacy NOT NULL pnr column (schema regression)")
    void testCreateBooking_PopulatesLegacyPnrColumn() {
        BookingRequest request = validSinglePassengerRequest();

        when(flightClient.getFlightById(10L)).thenReturn(sampleFlight);
        when(fareClient.getFaresByFlightId(10L)).thenReturn(economyFare("5000.00"));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));

        bookingService.createBooking(request);

        ArgumentCaptor<Booking> captor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(captor.capture());
        Booking persisted = captor.getValue();

        // The existing database defines pnr VARCHAR(10) NOT NULL with no default; the
        // entity must always supply a value or every insert fails with
        // "Field 'pnr' doesn't have a default value".
        assertNotNull(persisted.getPnr(), "legacy pnr column must be populated on insert");
        assertFalse(persisted.getPnr().isBlank());
        assertTrue(persisted.getPnr().length() <= 10, "pnr must fit into the VARCHAR(10) column");
        assertEquals(persisted.getBookingReference().substring(3), persisted.getPnr());
    }

    @Test
    @DisplayName("createBooking - Total amount equals fare plus meal charges")
    void testCreateBooking_TotalAmountIncludesMeals() {
        BookingRequest request = validSinglePassengerRequest();
        // A browser-supplied price is deliberately ignored; the meal id is resolved
        // against the live catalogue and that catalogue price is charged.
        request.getPassengers().get(0).setMealOptionId(7L);
        request.getPassengers().get(0).setMealPrice(new BigDecimal("1.00"));

        MealOptionDto meal = new MealOptionDto();
        meal.setId(7L);
        meal.setName("Herb Chicken");
        meal.setCategory("NON_VEGETARIAN");
        meal.setDietaryClassification("Non-Vegetarian");
        meal.setPrice(new BigDecimal("500.00"));
        meal.setIsComplimentary(false);
        meal.setAvailable(true);

        when(flightClient.getFlightById(10L)).thenReturn(sampleFlight);
        when(fareClient.getFaresByFlightId(10L)).thenReturn(economyFare("5000.00"));
        when(flightMealClient.getMealsForFlight(10L)).thenReturn(List.of(meal));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));

        BookingResponse response = bookingService.createBooking(request);

        assertEquals(0, new BigDecimal("5000.00").compareTo(response.getFareAmount()));
        assertEquals(0, new BigDecimal("5500.00").compareTo(response.getTotalAmount()));
    }

    @Test
    @DisplayName("createBooking - Passenger without a seat is rejected")
    void testCreateBooking_PassengerWithoutSeatRejected() {
        BookingRequest request = validSinglePassengerRequest();
        request.getPassengers().get(0).setSeatNumber(null);

        when(flightClient.getFlightById(10L)).thenReturn(sampleFlight);
        when(fareClient.getFaresByFlightId(10L)).thenReturn(economyFare("5000.00"));

        assertThrows(InvalidBookingException.class, () -> bookingService.createBooking(request));
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    /** The ECONOMY fare row fare-service publishes for the sample flight. */
    private List<FareDto> economyFare(String finalFare) {
        FareDto fare = new FareDto();
        fare.setId(1L);
        fare.setFlightId(10L);
        fare.setClassType("ECONOMY");
        fare.setBaseFare(new BigDecimal("4500.00"));
        fare.setTax(new BigDecimal("500.00"));
        fare.setDiscount(new BigDecimal("0.00"));
        fare.setFinalFare(new BigDecimal(finalFare));
        fare.setCurrency("INR");
        return Collections.singletonList(fare);
    }

    @Test
    @DisplayName("createBooking - Booking is priced by fare-service, not by the amount sent by the browser")
    void testCreateBooking_IgnoresClientSuppliedAmount() {
        BookingRequest request = validSinglePassengerRequest();
        request.setFareAmount(new BigDecimal("100.00"));
        request.getPassengers().get(0).setFareAmount(new BigDecimal("100.00"));

        when(flightClient.getFlightById(10L)).thenReturn(sampleFlight);
        when(fareClient.getFaresByFlightId(10L)).thenReturn(economyFare("5500.00"));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));

        BookingResponse response = bookingService.createBooking(request);

        assertEquals(0, new BigDecimal("5500.00").compareTo(response.getFareAmount()));
    }

    @Test
    @DisplayName("createBooking - A flight without a published fare is rejected, never charged at a made-up price")
    void testCreateBooking_MissingFareIsRejected() {
        BookingRequest request = validSinglePassengerRequest();

        when(flightClient.getFlightById(10L)).thenReturn(sampleFlight);
        when(fareClient.getFaresByFlightId(10L)).thenReturn(Collections.emptyList());

        FareUnavailableException ex = assertThrows(FareUnavailableException.class,
                () -> bookingService.createBooking(request));

        assertTrue(ex.getMessage().contains("No fare is published"));
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    @DisplayName("createBooking - A fare-service outage is reported instead of using the client amount")
    void testCreateBooking_FareServiceOutageIsRejected() {
        BookingRequest request = validSinglePassengerRequest();

        when(flightClient.getFlightById(10L)).thenReturn(sampleFlight);
        when(fareClient.getFaresByFlightId(10L)).thenThrow(new RuntimeException("Connection refused"));

        FareUnavailableException ex = assertThrows(FareUnavailableException.class,
                () -> bookingService.createBooking(request));

        assertTrue(ex.getMessage().contains("could not be verified"));
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    @DisplayName("createBooking - Flight cancelled throws FlightNotAvailableException")
    void testCreateBooking_FlightCancelled() {
        sampleFlight.setStatus("CANCELLED");
        when(flightClient.getFlightById(10L)).thenReturn(sampleFlight);

        BookingRequest request = new BookingRequest();
        request.setFlightId(10L);

        assertThrows(FlightNotAvailableException.class, () -> bookingService.createBooking(request));
    }

    @Test
    @DisplayName("createBooking - Missing passengers throws InvalidBookingException")
    void testCreateBooking_NoPassengers() {
        when(flightClient.getFlightById(10L)).thenReturn(sampleFlight);

        BookingRequest request = new BookingRequest();
        request.setFlightId(10L);
        request.setPassengers(null);
        request.setPassengerName(null);

        assertThrows(InvalidBookingException.class, () -> bookingService.createBooking(request));
    }

    @Test
    @DisplayName("getAllBookings - Returns list of mapped bookings")
    void testGetAllBookings() {
        // The service now asks the database for newest-first ordering via a Sort argument.
        when(bookingRepository.findAll(any(org.springframework.data.domain.Sort.class)))
                .thenReturn(Arrays.asList(sampleBooking));

        List<BookingResponse> list = bookingService.getAllBookings();

        assertNotNull(list);
        assertEquals(1, list.size());
        assertEquals("BK-ABCD1234", list.get(0).getBookingReference());
    }

    @Test
    @DisplayName("getBookingById - Success returns BookingResponse")
    void testGetBookingById_Success() {
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(sampleBooking));

        BookingResponse response = bookingService.getBookingById(1L);

        assertNotNull(response);
        assertEquals(1L, response.getId());
    }

    @Test
    @DisplayName("getBookingById - Throws ResourceNotFoundException when absent")
    void testGetBookingById_NotFound() {
        when(bookingRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> bookingService.getBookingById(99L));
    }

    @Test
    @DisplayName("getBookingByReference - Success returns booking")
    void testGetBookingByReference_Success() {
        when(bookingRepository.findByBookingReference("BK-ABCD1234")).thenReturn(Optional.of(sampleBooking));

        BookingResponse response = bookingService.getBookingByReference("BK-ABCD1234");

        assertNotNull(response);
        assertEquals("BK-ABCD1234", response.getBookingReference());
    }

    @Test
    @DisplayName("getBookingsByUserId - Returns user bookings")
    void testGetBookingsByUserId() {
        when(bookingRepository.findByUserIdOrderByCreatedAtDescIdDesc(100L))
                .thenReturn(Arrays.asList(sampleBooking));

        List<BookingResponse> list = bookingService.getBookingsByUserId(100L);

        assertNotNull(list);
        assertEquals(1, list.size());
    }

    @Test
    @DisplayName("cancelBooking - Cancels booking and releases seats")
    void testCancelBooking_Success() {
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(sampleBooking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(sampleBooking);

        BookingResponse response = bookingService.cancelBooking(1L);

        assertNotNull(response);
        assertEquals("CANCELLED", sampleBooking.getBookingStatus());
        verify(bookingRepository, times(1)).save(sampleBooking);
    }

    @Test
    @DisplayName("confirmBooking - Updates booking and payment status to confirmed/success")
    void testConfirmBooking_Success() {
        sampleBooking.setBookingStatus("PENDING");
        sampleBooking.setPaymentStatus("PENDING");

        when(bookingRepository.findById(1L)).thenReturn(Optional.of(sampleBooking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(sampleBooking);

        BookingResponse response = bookingService.confirmBooking(1L, 500L);

        assertNotNull(response);
        assertEquals("CONFIRMED", sampleBooking.getBookingStatus());
        assertEquals("SUCCESS", sampleBooking.getPaymentStatus());
    }

    @Test
    @DisplayName("handlePaymentFailure - Updates booking to CANCELLED and FAILED")
    void testHandlePaymentFailure() {
        sampleBooking.setBookingStatus("PENDING");
        sampleBooking.setPaymentStatus("PENDING");

        when(bookingRepository.findById(1L)).thenReturn(Optional.of(sampleBooking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(sampleBooking);

        bookingService.handlePaymentFailure(1L, "Card expired");

        assertEquals("FAILED", sampleBooking.getBookingStatus());
        assertEquals("FAILED", sampleBooking.getPaymentStatus());
    }

    @Test
    @DisplayName("handlePaymentFailure - Does not demote a booking that is already confirmed and paid")
    void testHandlePaymentFailure_IgnoresAlreadyPaidBooking() {
        sampleBooking.setBookingStatus("CONFIRMED");
        sampleBooking.setPaymentStatus("SUCCESS");

        when(bookingRepository.findById(1L)).thenReturn(Optional.of(sampleBooking));

        bookingService.handlePaymentFailure(1L, "late failure event");

        assertEquals("CONFIRMED", sampleBooking.getBookingStatus());
        assertEquals("SUCCESS", sampleBooking.getPaymentStatus());
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    @DisplayName("handlePaymentSuccess - Calls confirmBooking")
    void testHandlePaymentSuccess() {
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(sampleBooking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(sampleBooking);

        bookingService.handlePaymentSuccess(1L, 200L);

        assertEquals("CONFIRMED", sampleBooking.getBookingStatus());
    }

    // ------------------------------------------------------------------
    // Boarding pass eligibility: the booking record is the single authority
    // ------------------------------------------------------------------

    @Test
    @DisplayName("getBoardingPass - confirmed and paid booking is valid")
    void testGetBoardingPass_Valid() {
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(sampleBooking));
        when(flightClient.getFlightById(10L)).thenReturn(sampleFlight);

        BoardingPassResponse pass = bookingService.getBoardingPass("1", null, 100L, "CUSTOMER");

        assertEquals(BoardingPassResponse.STATE_VALID, pass.getBoardingPassState());
        assertTrue(pass.isEligibleForBoarding());
        assertNotNull(pass.getBoardingPassId());
        assertNotNull(pass.getVerificationToken());
    }

    @Test
    @DisplayName("getBoardingPass - cancelled booking produces a non-boarding pass")
    void testGetBoardingPass_Cancelled() {
        sampleBooking.setBookingStatus("CANCELLED");
        sampleBooking.setPaymentStatus("REFUNDED");
        sampleBooking.setCancellationStatus("CANCELLED");
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(sampleBooking));
        when(flightClient.getFlightById(10L)).thenReturn(sampleFlight);

        BoardingPassResponse pass = bookingService.getBoardingPass("1", null, 100L, "CUSTOMER");

        assertEquals(BoardingPassResponse.STATE_CANCELLED, pass.getBoardingPassState());
        assertFalse(pass.isEligibleForBoarding());
        assertTrue(pass.getReason().toLowerCase().contains("cancelled"));
    }

    @Test
    @DisplayName("getBoardingPass - a pass issued before a reschedule is superseded")
    void testGetBoardingPass_Superseded() {
        sampleBooking.setIsRescheduled(true);
        sampleBooking.setRescheduledAt(java.time.LocalDateTime.now());
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(sampleBooking));
        when(flightClient.getFlightById(10L)).thenReturn(sampleFlight);

        BoardingPassResponse pass = bookingService.getBoardingPass("1", "BP-BK-ABCD1234-v0", 100L, "CUSTOMER");

        assertEquals(BoardingPassResponse.STATE_SUPERSEDED, pass.getBoardingPassState());
        assertFalse(pass.isEligibleForBoarding());
    }

    @Test
    @DisplayName("getBoardingPass - unpaid booking is not eligible")
    void testGetBoardingPass_Unpaid() {
        sampleBooking.setPaymentStatus("PENDING");
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(sampleBooking));
        when(flightClient.getFlightById(10L)).thenReturn(sampleFlight);

        BoardingPassResponse pass = bookingService.getBoardingPass("1", null, 100L, "CUSTOMER");

        assertEquals(BoardingPassResponse.STATE_NOT_ELIGIBLE, pass.getBoardingPassState());
        assertFalse(pass.isEligibleForBoarding());
    }

    @Test
    @DisplayName("getBoardingPass - another customer cannot read the pass")
    void testGetBoardingPass_RejectsOtherCustomer() {
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(sampleBooking));

        assertThrows(com.flight.booking.exception.UnauthorizedBookingAccessException.class,
                () -> bookingService.getBoardingPass("1", null, 999L, "CUSTOMER"));
    }

    @Test
    @DisplayName("verifyBoardingPass - an old token for a cancelled booking is rejected")
    void testVerifyBoardingPass_RevokedWhenCancelled() {
        sampleBooking.setBookingStatus("CANCELLED");
        sampleBooking.setPaymentStatus("REFUNDED");
        when(bookingRepository.findByBookingReference("BK-ABCD1234")).thenReturn(Optional.of(sampleBooking));
        when(flightClient.getFlightById(10L)).thenReturn(sampleFlight);

        String token = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("BK-ABCD1234:BP-BK-ABCD1234-v0".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        BoardingPassResponse pass = bookingService.verifyBoardingPass(token, 100L, "CUSTOMER");

        assertEquals(BoardingPassResponse.STATE_CANCELLED, pass.getBoardingPassState());
        assertFalse(pass.isEligibleForBoarding());
    }

    @Test
    @DisplayName("confirmBooking - a cancelled booking can never be confirmed again")
    void testConfirmBooking_RefusesCancelledBooking() {
        sampleBooking.setBookingStatus("CANCELLED");
        sampleBooking.setCancellationStatus("CANCELLED");
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(sampleBooking));

        assertThrows(InvalidBookingException.class, () -> bookingService.confirmBooking(1L, 77L));
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    @DisplayName("rescheduleBooking - another customer cannot move the booking")
    void testRescheduleBooking_RejectsOtherCustomer() {
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(sampleBooking));
        RescheduleBookingRequest request = new RescheduleBookingRequest();
        request.setNewFlightId(20L);
        request.setNewSeatNumber("14A");

        assertThrows(com.flight.booking.exception.UnauthorizedBookingAccessException.class,
                () -> bookingService.rescheduleBooking("1", request, 999L, "CUSTOMER"));
    }

    @Test
    @DisplayName("rescheduleBooking - a cancelled booking cannot be rescheduled")
    void testRescheduleBooking_RejectsCancelledBooking() {
        sampleBooking.setBookingStatus("CANCELLED");
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(sampleBooking));
        RescheduleBookingRequest request = new RescheduleBookingRequest();
        request.setNewFlightId(20L);
        request.setNewSeatNumber("14A");

        assertThrows(InvalidBookingException.class,
                () -> bookingService.rescheduleBooking("1", request, 100L, "CUSTOMER"));
    }
}
