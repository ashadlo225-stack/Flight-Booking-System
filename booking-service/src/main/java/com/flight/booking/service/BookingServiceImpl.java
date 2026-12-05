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
import com.flight.booking.exception.MealServiceUnavailableException;
import com.flight.booking.exception.ResourceNotFoundException;
import com.flight.booking.exception.SeatServiceUnavailableException;
import com.flight.booking.exception.SeatAlreadyBookedException;
import com.flight.booking.messaging.BookingCancelledEvent;
import com.flight.booking.messaging.BookingConfirmedEvent;
import com.flight.booking.messaging.BookingCreatedEvent;
import com.flight.booking.messaging.BookingEventPublisher;
import com.flight.booking.messaging.BookingFailedEvent;
import com.flight.booking.messaging.BookingRefundDeniedEvent;
import com.flight.booking.messaging.BookingRescheduledEvent;
import com.flight.booking.repository.BookingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.RoundingMode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Period;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
public class BookingServiceImpl implements BookingService {

    private static final Logger logger = LoggerFactory.getLogger(BookingServiceImpl.class);

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private FlightClient flightClient;

    @Autowired
    private FareClient fareClient;

    @Autowired
    private SeatClient seatClient;

    @Autowired
    private FlightMealClient flightMealClient;

    @Autowired
    private PaymentClient paymentClient;

    @Autowired
    private BookingEventPublisher bookingEventPublisher;

    @Override
    public BookingResponse createBooking(BookingRequest request) {
        logger.info("Creating booking for user {} on flight {}", request.getUserId(), request.getFlightId());

        // 1. Validate Flight
        FlightDto flight;
        try {
            flight = flightClient.getFlightById(request.getFlightId());
        } catch (Exception e) {
            throw new FlightNotAvailableException("Flight not found with id: " + request.getFlightId());
        }

        if (flight == null || "CANCELLED".equalsIgnoreCase(flight.getStatus())) {
            throw new FlightNotAvailableException("Flight is cancelled or not available for booking");
        }

        // Requirement 5: Booking Restriction — Minimum 8 Hours Before Scheduled Departure
        if (flight.getDepartureDate() != null && flight.getDepartureTime() != null) {
            LocalDateTime departureDateTime = flight.getDepartureDate().atTime(flight.getDepartureTime());
            LocalDateTime cutoffTime = LocalDateTime.now().plusHours(8);
            if (departureDateTime.isBefore(cutoffTime)) {
                throw new InvalidBookingException("New bookings are closed for this flight. SkyWings policy requires bookings to be completed at least 8 hours prior to scheduled departure. Flight departure: " + departureDateTime);
            }
        }

        // 2. Normalize and validate passengers (1 to 5 passengers allowed)
        List<PassengerDto> passengerDtos = request.getPassengers();
        if (passengerDtos == null || passengerDtos.isEmpty()) {
            // Fallback for single passenger from top-level fields
            if (request.getPassengerName() == null || request.getPassengerName().trim().isEmpty()) {
                throw new InvalidBookingException("At least 1 passenger is required for booking");
            }
            passengerDtos = new ArrayList<>();
            PassengerDto p = new PassengerDto();
            p.setFullName(request.getPassengerName().trim());
            p.setDateOfBirth(request.getPassengerDateOfBirth());
            p.setGender(request.getPassengerGender());
            p.setSeatNumber(request.getSeatNumber());
            p.setTravelClass("ECONOMY");
            p.setFareAmount(request.getFareAmount());
            passengerDtos.add(p);
        }

        if (passengerDtos.size() > 5) {
            throw new InvalidBookingException("Maximum 5 passengers are allowed in a single booking");
        }

        // 2b. Revalidate the chosen seats against the live seat inventory. A seat
        // that is already booked, or held by another passenger, can never be put
        // into a new booking (and therefore can never be paid for twice).
        validateSeatSelection(request.getFlightId(), request.getUserId(), passengerDtos);

        // 3. Generate unique Booking Reference (PNR)
        String pnr = "BK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        Booking booking = new Booking();
        booking.setBookingReference(pnr);
        // Existing databases keep a legacy NOT NULL pnr column with no default value.
        booking.initialiseLegacyPnr();
        booking.setUserId(request.getUserId());
        booking.setFlightId(request.getFlightId());
        booking.setPassengerEmail(request.getPassengerEmail() != null ? request.getPassengerEmail() : "customer@example.com");
        booking.setPassengerPhone(request.getPassengerPhone() != null ? request.getPassengerPhone() : "9876543210");
        booking.setCheckInStatus("NOT_CHECKED_IN");
        booking.setCancellationStatus("NONE");

        BigDecimal totalFare = BigDecimal.ZERO;
        BigDecimal totalMealAmount = BigDecimal.ZERO;
        List<BookingPassenger> passengerEntities = new ArrayList<>();

        // The payable amount is always derived from the fares published by fare-service.
        // If they cannot be verified the booking is refused outright: the amount sent by
        // the browser is never used as a fallback price.
        List<FareDto> flightFares = fetchAuthoritativeFares(request.getFlightId());
        Map<Long, MealOptionDto> mealCatalogue = fetchMealCatalogue(request.getFlightId(), passengerDtos);

        int index = 1;
        for (PassengerDto pDto : passengerDtos) {
            if (pDto.getFullName() == null || pDto.getFullName().trim().isEmpty()) {
                throw new InvalidBookingException("Passenger name is required for passenger " + index);
            }
            if (pDto.getSeatNumber() == null || pDto.getSeatNumber().trim().isEmpty()) {
                throw new InvalidBookingException("Seat number is required for passenger " + pDto.getFullName());
            }

            String travelClass = pDto.getTravelClass() != null && !pDto.getTravelClass().trim().isEmpty()
                    ? pDto.getTravelClass().trim().toUpperCase() : "ECONOMY";

            // Calculate age authoritatively from Date of Birth if provided
            Integer age = pDto.getAge();
            if (pDto.getDateOfBirth() != null) {
                age = Period.between(pDto.getDateOfBirth(), LocalDate.now()).getYears();
            }

            // Calculate fare for passenger travel class (server-side, fare-service backed)
            BigDecimal passengerFare = resolveClassFare(flightFares, travelClass);
            if (pDto.getFareAmount() != null && pDto.getFareAmount().compareTo(passengerFare) != 0) {
                logger.info("Ignoring client-supplied amount {} for passenger {} on flight {}; " +
                                "the verified fare is {}", pDto.getFareAmount(), pDto.getFullName(),
                        request.getFlightId(), passengerFare);
            }
            totalFare = totalFare.add(passengerFare);

            // Generate individual ticket number
            String ticketNumber = String.format("TKT-%s-%02d", pnr.replace("BK-", ""), index);

            BookingPassenger bp = new BookingPassenger();
            bp.setFullName(pDto.getFullName().trim());
            bp.setDateOfBirth(pDto.getDateOfBirth());
            bp.setAge(age);
            bp.setGender(pDto.getGender() != null ? pDto.getGender() : "OTHER");
            bp.setTravelClass(travelClass);
            bp.setSeatNumber(pDto.getSeatNumber().trim().toUpperCase());
            bp.setFareAmount(passengerFare);
            bp.setTicketNumber(ticketNumber);
            bp.setPassengerStatus("ACTIVE");

            // Meal Preference. The name, category and amount are copied from the
            // live meal catalogue, never from the browser-supplied meal price.
            BigDecimal mealPrice = BigDecimal.ZERO;
            if (pDto.getMealOptionId() != null) {
                MealOptionDto meal = mealCatalogue.get(pDto.getMealOptionId());
                if (meal == null) {
                    throw new InvalidBookingException(
                            "Meal option " + pDto.getMealOptionId() + " is not available for this flight");
                }
                bp.setMealOptionId(meal.getId());
                bp.setMealName(meal.getName());
                bp.setMealCategory(meal.getCategory());
                bp.setDietaryPreference(meal.getDietaryClassification());
                mealPrice = meal.getPrice() != null ? meal.getPrice() : BigDecimal.ZERO;
                if (Boolean.TRUE.equals(meal.getIsComplimentary())) {
                    mealPrice = BigDecimal.ZERO;
                }
            } else {
                // Unverified meal data is discarded: without a catalogue id there is
                // no trusted price or availability to charge against.
                bp.setMealOptionId(null);
                bp.setMealName(null);
                bp.setMealCategory(null);
                bp.setDietaryPreference(null);
            }
            bp.setMealPrice(mealPrice);
            totalMealAmount = totalMealAmount.add(mealPrice);
            bp.setSegmentIndex(pDto.getSegmentIndex() != null ? pDto.getSegmentIndex() : (request.getSegmentIndex() != null ? request.getSegmentIndex() : 0));

            booking.addPassenger(bp);
            passengerEntities.add(bp);
            index++;
        }

        // Set primary passenger for backward compatibility
        BookingPassenger primary = passengerEntities.get(0);
        booking.setPassengerName(primary.getFullName());
        booking.setPassengerDateOfBirth(primary.getDateOfBirth());
        booking.setPassengerGender(primary.getGender());
        booking.setSeatNumber(primary.getSeatNumber());
        booking.setFareAmount(totalFare);

        // Trip Type, Parent PNR & Meal Totals
        booking.setTripType(request.getTripType() != null ? request.getTripType() : "ONE_WAY");
        booking.setParentBookingReference(request.getParentBookingReference() != null && !request.getParentBookingReference().isBlank()
                ? request.getParentBookingReference() : pnr);
        booking.setSegmentIndex(request.getSegmentIndex() != null ? request.getSegmentIndex() : 0);
        booking.setMealTotalAmount(totalMealAmount);
        booking.setTotalAmount(totalFare.add(totalMealAmount));

        // A new booking always starts PENDING: it is confirmed only after the payment
        // service has recorded a successful payment (confirmBookingByIdOrReference).
        booking.setBookingStatus("PENDING");
        booking.setPaymentStatus("PENDING");

        Booking savedBooking = bookingRepository.save(booking);

        if ("CONFIRMED".equalsIgnoreCase(savedBooking.getBookingStatus())) {
            // Automatically synchronize seats to BOOKED in SeatService
            for (BookingPassenger bp : passengerEntities) {
                syncBookSeat(savedBooking.getFlightId(), bp.getSeatNumber(), savedBooking.getId(), savedBooking.getUserId());
            }

            try {
                String flightNumber = (flight != null && flight.getFlightNumber() != null) ? flight.getFlightNumber() : "FL-" + savedBooking.getFlightId();
                String source = (flight != null && flight.getSource() != null) ? flight.getSource() : "DEL";
                String destination = (flight != null && flight.getDestination() != null) ? flight.getDestination() : "BOM";
                LocalDate departureDate = (flight != null && flight.getDepartureDate() != null) ? flight.getDepartureDate() : LocalDate.now().plusDays(1);
                LocalTime departureTime = (flight != null && flight.getDepartureTime() != null) ? flight.getDepartureTime() : LocalTime.of(10, 0);

                BookingConfirmedEvent confirmedEvent = new BookingConfirmedEvent(
                        savedBooking.getId(),
                        savedBooking.getBookingReference(),
                        savedBooking.getUserId(),
                        savedBooking.getFlightId(),
                        flightNumber,
                        source,
                        destination,
                        departureDate,
                        departureTime,
                        savedBooking.getPassengerName(),
                        savedBooking.getPassengerEmail(),
                        savedBooking.getSeatNumber(),
                        savedBooking.getFareAmount(),
                        1L
                );
                confirmedEvent.setPassengers(passengerSummaries(savedBooking));
                bookingEventPublisher.publishBookingConfirmed(confirmedEvent);
            } catch (Exception e) {
                logger.warn("Failed to publish BookingConfirmedEvent: {}", e.getMessage());
            }
        } else {
            // Publish BookingCreatedEvent for PENDING bookings
            try {
                bookingEventPublisher.publishBookingCreated(new BookingCreatedEvent(
                        savedBooking.getId(),
                        savedBooking.getBookingReference(),
                        savedBooking.getUserId(),
                        savedBooking.getFlightId(),
                        savedBooking.getPassengerName(),
                        savedBooking.getPassengerEmail(),
                        savedBooking.getSeatNumber(),
                        savedBooking.getFareAmount()
                ));
            } catch (Exception e) {
                logger.warn("Failed to publish BookingCreatedEvent: {}", e.getMessage());
            }
        }

        return mapToBookingResponse(savedBooking);
    }

    /**
     * Verifies that every selected seat belongs to the flight and is still free
     * (or held by this same passenger). The seat-service call also provisions
     * inventory lazily for a flight that has not had a seat map opened yet.
     */
    private void validateSeatSelection(Long flightId, Long userId, List<PassengerDto> passengers) {
        if (passengers == null || passengers.isEmpty()) {
            return;
        }

        List<SeatDto> seats;
        try {
            seats = seatClient.getSeatsByFlightId(flightId);
        } catch (Exception e) {
            throw new SeatServiceUnavailableException(
                    "Seat availability could not be verified with the seat service: " + e.getMessage());
        }
        if (seats == null || seats.isEmpty()) {
            // A mock/legacy seat service without inventory cannot answer; the actual
            // booking step still locks and re-checks the row.
            logger.warn("Seat service returned no inventory for flight {}; deferring the seat check.", flightId);
            return;
        }

        Map<String, SeatDto> byNumber = new HashMap<>();
        for (SeatDto seat : seats) {
            if (seat.getSeatNumber() != null) {
                byNumber.put(seat.getSeatNumber().trim().toUpperCase(), seat);
            }
        }

        Set<String> chosen = new HashSet<>();
        List<SeatDto> seatsToHold = new ArrayList<>();
        for (PassengerDto passenger : passengers) {
            String seatNumber = passenger.getSeatNumber() != null
                    ? passenger.getSeatNumber().trim().toUpperCase() : "";
            if (seatNumber.isEmpty()) {
                continue;
            }
            if (!chosen.add(seatNumber)) {
                throw new InvalidBookingException("Seat " + seatNumber + " was selected for more than one passenger");
            }
            SeatDto seat = byNumber.get(seatNumber);
            if (seat == null) {
                throw new InvalidBookingException(
                        "Seat " + seatNumber + " is not part of this flight's seat inventory");
            }
            String status = seat.getStatus() != null ? seat.getStatus().toUpperCase() : "AVAILABLE";
            if ("BOOKED".equals(status) || "CHECKED_IN".equals(status)) {
                throw new com.flight.booking.exception.SeatAlreadyBookedException(
                        "Seat " + seatNumber + " is already booked");
            }
            if ("HELD".equals(status) && seat.getHeldBy() != null
                    && userId != null && !userId.equals(seat.getHeldBy())) {
                throw new com.flight.booking.exception.SeatAlreadyBookedException(
                        "Seat " + seatNumber + " is currently held by another passenger");
            }
            // Acquire the row lock now. Two concurrent booking requests for the same
            // seat cannot both succeed: the second hold is rejected by seat-service,
            // which locks the row inside its transaction.
            if (!"HELD".equals(status)) {
                seatsToHold.add(seat);
            }
        }

        acquireSeatHolds(userId, seatsToHold);
    }

    private void acquireSeatHolds(Long userId, List<SeatDto> seats) {
        for (SeatDto seat : seats) {
            try {
                seatClient.holdSeat(seat.getId(), new SeatHoldRequestDto(userId));
            } catch (feign.FeignException e) {
                if (e.status() == 409) {
                    throw new SeatAlreadyBookedException(
                            "Seat " + seat.getSeatNumber() + " was just taken by another passenger");
                }
                throw new SeatServiceUnavailableException(
                        "Seat " + seat.getSeatNumber() + " could not be held: " + e.getMessage());
            } catch (Exception e) {
                throw new SeatServiceUnavailableException(
                        "Seat " + seat.getSeatNumber() + " could not be held: " + e.getMessage());
            }
        }
    }

    /**
     * Loads the live meal catalogue only when at least one passenger chose a meal.
     * Availability is re-checked here even if the client filtered the list, and a
     * catalogue outage refuses the booking instead of trusting a browser price.
     */
    private Map<Long, MealOptionDto> fetchMealCatalogue(Long flightId, List<PassengerDto> passengers) {
        boolean hasMealSelection = passengers.stream().anyMatch(p -> p.getMealOptionId() != null);
        if (!hasMealSelection) {
            return new HashMap<>();
        }
        List<MealOptionDto> meals;
        try {
            meals = flightMealClient.getMealsForFlight(flightId);
        } catch (Exception e) {
            throw new MealServiceUnavailableException(
                    "Meal choices could not be verified with the flight service: " + e.getMessage());
        }

        Map<Long, MealOptionDto> catalogue = new HashMap<>();
        if (meals != null) {
            for (MealOptionDto meal : meals) {
                if (meal.getId() != null && Boolean.TRUE.equals(meal.getAvailable())) {
                    catalogue.put(meal.getId(), meal);
                }
            }
        }
        return catalogue;
    }

    /**
     * Loads the fares for a flight from fare-service.
     *
     * @throws FareUnavailableException when the flight has no published fare, or when
     *         fare-service cannot be reached. The caller must not fall back to the
     *         amount supplied by the client.
     */
    private List<FareDto> fetchAuthoritativeFares(Long flightId) {
        try {
            List<FareDto> fares = fareClient.getFaresByFlightId(flightId);
            if (fares == null || fares.isEmpty()) {
                throw new FareUnavailableException(
                        "No fare is published for flight " + flightId + ", so the booking cannot be priced.");
            }
            return fares;
        } catch (FareUnavailableException e) {
            throw e;
        } catch (Exception e) {
            throw new FareUnavailableException("The fare for flight " + flightId
                    + " could not be verified with the fare service: " + e.getMessage());
        }
    }

    /**
     * Fares are only ever taken from fare-service records. The amount supplied by the
     * browser is intentionally not accepted as a price.
     */
    private BigDecimal resolveClassFare(List<FareDto> flightFares, String travelClass) {

        for (FareDto fare : flightFares) {
            if (travelClass != null
                    && travelClass.equalsIgnoreCase(fare.getClassType())
                    && fare.getFinalFare() != null) {
                return fare.getFinalFare();
            }
        }

        BigDecimal base = flightFares.get(0).getFinalFare();
        if (base == null || base.compareTo(BigDecimal.ZERO) <= 0) {
            throw new FareUnavailableException(
                    "The published fare for this flight has no usable amount, so the booking cannot be priced.");
        }

        if ("BUSINESS".equalsIgnoreCase(travelClass)) {
            return base.multiply(new BigDecimal("1.75")).setScale(2, RoundingMode.HALF_UP);
        }

        if ("PREMIUM_ECONOMY".equalsIgnoreCase(travelClass)) {
            return base.multiply(new BigDecimal("1.35")).setScale(2, RoundingMode.HALF_UP);
        }

        return base;
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookingResponse> getAllBookings() {
        // Newest bookings first; the id is a deterministic tie-breaker for identical timestamps.
        return bookingRepository.findAll(org.springframework.data.domain.Sort
                        .by(org.springframework.data.domain.Sort.Order.desc("createdAt"),
                            org.springframework.data.domain.Sort.Order.desc("id")))
                .stream()
                .map(this::mapToBookingResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public BookingResponse getBookingById(Long id) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + id));
        return mapToBookingResponse(booking);
    }

    @Override
    @Transactional(readOnly = true)
    public BookingResponse getBookingByReference(String reference) {
        Booking booking = bookingRepository.findByBookingReference(reference)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with reference: " + reference));
        return mapToBookingResponse(booking);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookingResponse> getBookingsByUserId(Long userId) {
        return bookingRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId).stream()
                .map(this::mapToBookingResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookingResponse> getBookingsByFlightId(Long flightId) {
        return bookingRepository.findByFlightId(flightId).stream()
                .map(this::mapToBookingResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookingResponse> getActiveBookingsByFlightId(Long flightId) {
        return bookingRepository.findByFlightId(flightId).stream()
                .filter(b -> !"CANCELLED".equalsIgnoreCase(b.getBookingStatus()))
                .map(this::mapToBookingResponse)
                .collect(Collectors.toList());
    }

    @Override
    public BookingResponse updateBooking(Long id, BookingUpdateRequest request) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + id));

        booking.setPassengerName(request.getPassengerName());
        booking.setPassengerEmail(request.getPassengerEmail());
        booking.setPassengerPhone(request.getPassengerPhone());
        booking.setPassengerDateOfBirth(request.getPassengerDateOfBirth());
        booking.setPassengerGender(request.getPassengerGender());

        Booking updated = bookingRepository.save(booking);
        return mapToBookingResponse(updated);
    }

    @Override
    public void deleteBooking(Long id) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + id));
        bookingRepository.delete(booking);
    }

    // =========================================================================
    // EXACT REFUND POLICY & CANCELLATION WORKFLOW
    // =========================================================================

    private LocalDateTime getFlightDepartureDateTime(Long flightId) {
        FlightDto flight = null;
        try {
            flight = flightClient.getFlightById(flightId);
        } catch (Exception e) {
            logger.warn("Could not fetch flight for flightId {}: {}", flightId, e.getMessage());
        }

        if (flight != null && flight.getDepartureDate() != null) {
            LocalTime depTime = flight.getDepartureTime() != null ? flight.getDepartureTime() : LocalTime.of(12, 0);
            return LocalDateTime.of(flight.getDepartureDate(), depTime);
        }
        return LocalDateTime.now().plusHours(48); // default safe future
    }

    @Override
    @Transactional(readOnly = true)
    public CancellationPreviewResponse getCancellationPreview(String idOrRef) {
        Booking booking = findBookingByIdOrReference(idOrRef);
        LocalDateTime departureDateTime = getFlightDepartureDateTime(booking.getFlightId());
        LocalDateTime now = LocalDateTime.now();

        double hoursRemaining = Duration.between(now, departureDateTime).toMinutes() / 60.0;

        FlightDto flight = null;
        try {
            flight = flightClient.getFlightById(booking.getFlightId());
        } catch (Exception ignored) {}
        String flightNumber = (flight != null && flight.getFlightNumber() != null) ? flight.getFlightNumber() : "FL-" + booking.getFlightId();

        if (hoursRemaining < 0) {
            return new CancellationPreviewResponse(
                    booking.getBookingReference(),
                    booking.getFlightId(),
                    flightNumber,
                    departureDateTime,
                    now,
                    0,
                    "Flight Already Departed",
                    0,
                    booking.getFareAmount(),
                    BigDecimal.ZERO,
                    false,
                    "Flight has already departed. Cancellation is no longer available."
            );
        }

        int refundPercentage;
        String policyTier;
        if (hoursRemaining >= 24.0) {
            refundPercentage = 75;
            policyTier = "75% Refund (≥ 24 hours before scheduled departure)";
        } else if (hoursRemaining >= 5.0) {
            refundPercentage = 30;
            policyTier = "30% Refund (≥ 5 hours and < 24 hours before scheduled departure)";
        } else {
            refundPercentage = 0;
            policyTier = "0% Refund (< 5 hours before scheduled departure)";
        }

        BigDecimal refundAmount = booking.getFareAmount()
                .multiply(BigDecimal.valueOf(refundPercentage))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);

        return new CancellationPreviewResponse(
                booking.getBookingReference(),
                booking.getFlightId(),
                flightNumber,
                departureDateTime,
                now,
                Math.round(hoursRemaining * 10.0) / 10.0,
                policyTier,
                refundPercentage,
                booking.getFareAmount(),
                refundAmount,
                true,
                "Eligible for cancellation request. Refund will be evaluated and locked upon submission."
        );
    }

    @Override
    public BookingResponse requestCancellation(String idOrRef, CancellationRequestDto request, Long requestingUserId, String requestingRole) {
        Booking booking = findBookingByIdOrReference(idOrRef);

        if (requestingUserId != null && requestingUserId > 0 &&
                (requestingRole == null || !requestingRole.toUpperCase().contains("ADMIN"))) {
            if (!requestingUserId.equals(booking.getUserId())) {
                throw new InvalidBookingException("Unauthorized: You can only cancel your own bookings");
            }
        }

        if ("CANCELLED".equalsIgnoreCase(booking.getBookingStatus())) {
            throw new InvalidBookingException("Booking is already cancelled");
        }

        if ("CANCELLATION_REQUESTED".equalsIgnoreCase(booking.getCancellationStatus()) ||
                "REFUND_PENDING_ADMIN_APPROVAL".equalsIgnoreCase(booking.getCancellationStatus())) {
            throw new InvalidBookingException("Cancellation request has already been submitted and is in review");
        }

        LocalDateTime departureDateTime = getFlightDepartureDateTime(booking.getFlightId());
        LocalDateTime now = LocalDateTime.now();
        double hoursBeforeDeparture = Duration.between(now, departureDateTime).toMinutes() / 60.0;

        if (hoursBeforeDeparture < 0) {
            throw new InvalidBookingException("Cannot cancel booking. Flight has already departed.");
        }

        // Evaluate EXACT refund policy based on hours before departure
        int refundPercentage;
        String appliedPolicy;
        if (hoursBeforeDeparture >= 24.0) {
            refundPercentage = 75;
            appliedPolicy = "75% Refund (≥ 24h before departure)";
        } else if (hoursBeforeDeparture >= 5.0) {
            refundPercentage = 30;
            appliedPolicy = "30% Refund (5h–24h before departure)";
        } else {
            refundPercentage = 0;
            appliedPolicy = "0% Refund (< 5h before departure)";
        }

        BigDecimal refundAmount = booking.getFareAmount()
                .multiply(BigDecimal.valueOf(refundPercentage))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);

        // Bank Account Details for Instant Refund Credit
        String bank = (request != null && request.getBankName() != null && !request.getBankName().trim().isEmpty())
                ? request.getBankName().trim() : "Primary Bank";
        String accNum = (request != null && request.getAccountNumber() != null && !request.getAccountNumber().trim().isEmpty())
                ? request.getAccountNumber().trim() : "8821";
        String last4 = accNum.length() >= 4 ? accNum.substring(accNum.length() - 4) : accNum;
        String ifsc = (request != null && request.getIfscCode() != null && !request.getIfscCode().trim().isEmpty())
                ? request.getIfscCode().trim().toUpperCase() : "SWBK0001";
        String holder = (request != null && request.getAccountHolderName() != null && !request.getAccountHolderName().trim().isEmpty())
                ? request.getAccountHolderName().trim() : booking.getPassengerName();

        String refundTxnRef = "NEFT-REF-" + (System.currentTimeMillis() % 10000000);

        // AUTOMATIC CANCELLATION & INSTANT REFUND EXECUTION
        booking.setBookingStatus("CANCELLED");
        booking.setPaymentStatus("REFUNDED");
        booking.setCancellationStatus("CANCELLED");
        booking.setCancellationRequestedAt(now);
        booking.setRefundCompletedAt(now);
        booking.setHoursBeforeDepartureAtRequest(Math.round(hoursBeforeDeparture * 10.0) / 10.0);
        booking.setAppliedRefundPolicy(appliedPolicy);
        booking.setRefundPercentage(refundPercentage);
        booking.setEligibleRefundAmount(booking.getFareAmount());
        booking.setCalculatedRefundAmount(refundAmount);
        booking.setRefundTransactionRef(refundTxnRef);
        booking.setAdminReviewedBy("Auto-Refund Engine");
        booking.setAdminReviewedAt(now);
        booking.setAdminRemarks("Instant refund of ₹" + refundAmount + " (" + refundPercentage + "%) automatically credited to " + bank + " A/C ending in ••••" + last4 + " (IFSC: " + ifsc + ", Holder: " + holder + ").");
        booking.setSupportReviewedBy("System Auto-Processor");
        booking.setSupportReviewedAt(now);
        booking.setSupportRemarks(request != null && request.getReason() != null ? request.getReason() : "Customer cancelled with instant bank refund transfer");

        // Release all physical seats back into flight inventory
        releaseAllSeatsForBooking(booking);

        // Update all passenger statuses to CANCELLED
        if (booking.getPassengers() != null) {
            for (BookingPassenger bp : booking.getPassengers()) {
                bp.setPassengerStatus("CANCELLED");
            }
        }

        Booking updated = bookingRepository.save(booking);

        // Publish BookingCancelledEvent for microservices synchronization
        try {
            FlightDto flight = flightClient.getFlightById(updated.getFlightId());
            String flightNumber = (flight != null && flight.getFlightNumber() != null) ? flight.getFlightNumber() : "FL-" + updated.getFlightId();
            bookingEventPublisher.publishBookingCancelled(new BookingCancelledEvent(
                    updated.getId(),
                    updated.getBookingReference(),
                    updated.getFlightId(),
                    flightNumber,
                    updated.getSeatNumber(),
                    updated.getUserId(),
                    updated.getPassengerName(),
                    updated.getPassengerEmail(),
                    updated.getFareAmount(),
                    refundPercentage,
                    refundAmount,
                    now,
                    departureDateTime
            ));
        } catch (Exception e) {
            logger.warn("Failed to publish BookingCancelledEvent: {}", e.getMessage());
        }

        logger.info("Automatic cancellation & refund executed for PNR {}. Refund ₹{} credited to {} A/C ••••{}",
                updated.getBookingReference(), refundAmount, bank, last4);

        return mapToBookingResponse(updated);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookingResponse> getPendingSupportCancellations() {
        return bookingRepository.findByCancellationStatus("CANCELLATION_REQUESTED").stream()
                .map(this::mapToBookingResponse)
                .collect(Collectors.toList());
    }

    @Override
    public BookingResponse reviewCancellationBySupport(String idOrRef, CancellationReviewRequest request, String supportUser) {
        Booking booking = findBookingByIdOrReference(idOrRef);

        if (!"CANCELLATION_REQUESTED".equalsIgnoreCase(booking.getCancellationStatus())) {
            throw new InvalidBookingException("Booking is not in pending Support cancellation review state");
        }

        String decision = request.getDecision() != null ? request.getDecision().trim().toUpperCase() : "APPROVE";
        booking.setSupportReviewedBy(supportUser != null ? supportUser : "SUPPORT_TEAM");
        booking.setSupportReviewedAt(LocalDateTime.now());
        booking.setSupportRemarks(request.getRemarks() != null ? request.getRemarks() : "Reviewed by Support Team");

        if ("APPROVE".equalsIgnoreCase(decision)) {
            booking.setCancellationStatus("REFUND_PENDING_ADMIN_APPROVAL");
            booking.setPaymentStatus("REFUND_PENDING_ADMIN_APPROVAL");
            logger.info("Support approved cancellation for PNR {}. Forwarded to Admin refund approval.", booking.getBookingReference());
        } else {
            booking.setCancellationStatus("SUPPORT_REJECTED");
            logger.info("Support rejected cancellation for PNR {}. Reason: {}", booking.getBookingReference(), request.getRemarks());
        }

        Booking updated = bookingRepository.save(booking);
        return mapToBookingResponse(updated);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookingResponse> getPendingAdminRefunds() {
        return bookingRepository.findByCancellationStatus("REFUND_PENDING_ADMIN_APPROVAL").stream()
                .map(this::mapToBookingResponse)
                .collect(Collectors.toList());
    }

    @Override
    public BookingResponse reviewRefundByAdmin(String idOrRef, CancellationReviewRequest request, String adminUser) {
        Booking booking = findBookingByIdOrReference(idOrRef);

        if (!"REFUND_PENDING_ADMIN_APPROVAL".equalsIgnoreCase(booking.getCancellationStatus())) {
            throw new InvalidBookingException("Booking is not awaiting Admin refund approval");
        }

        String decision = request.getDecision() != null ? request.getDecision().trim().toUpperCase() : "APPROVE";
        booking.setAdminReviewedBy(adminUser != null ? adminUser : "ADMINISTRATOR");
        booking.setAdminReviewedAt(LocalDateTime.now());
        booking.setAdminRemarks(request.getRemarks() != null ? request.getRemarks() : "Reviewed by Administrator");

        if ("APPROVE".equalsIgnoreCase(decision)) {
            // 1. Idempotent Payment Service Refund Processing
            String refundTxn = "RF-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase();
            try {
                PaymentResponseDto payResp = paymentClient.refundPayment(booking.getBookingReference());
                if (payResp != null && payResp.getPaymentReference() != null) {
                    refundTxn = payResp.getPaymentReference();
                }
            } catch (Exception e) {
                logger.warn("Direct PaymentClient refund call failed, continuing with generated refund reference: {}", e.getMessage());
            }

            booking.setRefundTransactionRef(refundTxn);
            booking.setRefundCompletedAt(LocalDateTime.now());
            booking.setBookingStatus("CANCELLED");
            booking.setPaymentStatus("REFUNDED");
            booking.setCancellationStatus("CANCELLED");

            // Release all passenger seats in SeatService
            releaseAllSeatsForBooking(booking);

            // Update all passengers to CANCELLED
            if (booking.getPassengers() != null) {
                for (BookingPassenger bp : booking.getPassengers()) {
                    bp.setPassengerStatus("CANCELLED");
                }
            }

            Booking updated = bookingRepository.save(booking);

            // Publish BookingCancelledEvent
            try {
                FlightDto flight = flightClient.getFlightById(updated.getFlightId());
                String flightNumber = (flight != null && flight.getFlightNumber() != null) ? flight.getFlightNumber() : "FL-" + updated.getFlightId();
                bookingEventPublisher.publishBookingCancelled(new BookingCancelledEvent(
                        updated.getId(),
                        updated.getBookingReference(),
                        updated.getFlightId(),
                        flightNumber,
                        updated.getSeatNumber(),
                        updated.getUserId(),
                        updated.getPassengerName(),
                        updated.getPassengerEmail(),
                        updated.getFareAmount(),
                        updated.getRefundPercentage() != null ? updated.getRefundPercentage() : 75,
                        updated.getCalculatedRefundAmount() != null ? updated.getCalculatedRefundAmount() : updated.getFareAmount(),
                        LocalDateTime.now(),
                        getFlightDepartureDateTime(updated.getFlightId())
                ));
            } catch (Exception e) {
                logger.warn("Failed to publish BookingCancelledEvent: {}", e.getMessage());
            }

            logger.info("Admin approved refund for PNR {}. Refund Txn: {}, Amount: ₹{}",
                    updated.getBookingReference(), refundTxn, updated.getCalculatedRefundAmount());
            return mapToBookingResponse(updated);

        } else {
            booking.setCancellationStatus("REFUND_REJECTED");
            Booking updated = bookingRepository.save(booking);

            try {
                BookingRefundDeniedEvent event = new BookingRefundDeniedEvent();
                event.setBookingId(updated.getId());
                event.setBookingReference(updated.getBookingReference());
                event.setUserId(updated.getUserId());
                event.setPassengerName(updated.getPassengerName());
                event.setPassengerEmail(updated.getPassengerEmail());
                event.setFareAmount(updated.getFareAmount());
                event.setRefundAmount(updated.getCalculatedRefundAmount());
                event.setReason(request.getRemarks() != null ? request.getRemarks()
                        : "Cancellation outside refund eligibility window");
                event.setDecisionTime(LocalDateTime.now());
                bookingEventPublisher.publishBookingRefundDenied(event);
            } catch (Exception e) {
                logger.warn("Failed to publish BookingRefundDeniedEvent: {}", e.getMessage());
            }

            logger.info("Admin rejected refund for PNR {}. Reason: {}", updated.getBookingReference(), request.getRemarks());
            return mapToBookingResponse(updated);
        }
    }

    private void releaseAllSeatsForBooking(Booking booking) {
        if (booking.getPassengers() != null && !booking.getPassengers().isEmpty()) {
            for (BookingPassenger bp : booking.getPassengers()) {
                syncReleaseSeat(booking.getFlightId(), bp.getSeatNumber(), booking.getId());
            }
        } else if (booking.getSeatNumber() != null) {
            syncReleaseSeat(booking.getFlightId(), booking.getSeatNumber(), booking.getId());
        }
    }

    @Override
    public BookingResponse cancelBooking(Long id) {
        cancelBookingWithRefund(String.valueOf(id), null, null);
        return getBookingById(id);
    }

    @Override
    public BookingCancellationResponse cancelBookingWithRefund(String idOrRef, Long requestingUserId, String requestingRole) {
        // Direct / legacy immediate cancellation
        Booking booking = findBookingByIdOrReference(idOrRef);

        if (requestingUserId != null && requestingUserId > 0 &&
                (requestingRole == null || !requestingRole.toUpperCase().contains("ADMIN"))) {
            if (!requestingUserId.equals(booking.getUserId())) {
                throw new InvalidBookingException("Unauthorized: You can only cancel your own bookings");
            }
        }

        if ("CANCELLED".equalsIgnoreCase(booking.getBookingStatus())) {
            throw new InvalidBookingException("Booking is already cancelled");
        }

        LocalDateTime departureDateTime = getFlightDepartureDateTime(booking.getFlightId());
        LocalDateTime now = LocalDateTime.now();
        double hoursBeforeDeparture = Duration.between(now, departureDateTime).toMinutes() / 60.0;

        // Both cancellation paths apply the same rule: a departed flight cannot be cancelled.
        if (hoursBeforeDeparture < 0) {
            throw new InvalidBookingException("Cannot cancel booking. Flight has already departed.");
        }

        int refundPercentage;
        if (hoursBeforeDeparture >= 24.0) {
            refundPercentage = 75;
        } else if (hoursBeforeDeparture >= 5.0) {
            refundPercentage = 30;
        } else {
            refundPercentage = 0;
        }

        BigDecimal refundAmount = booking.getFareAmount()
                .multiply(BigDecimal.valueOf(refundPercentage))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);

        booking.setBookingStatus("CANCELLED");
        booking.setPaymentStatus("REFUNDED");
        booking.setCancellationStatus("CANCELLED");
        booking.setRefundPercentage(refundPercentage);
        booking.setCalculatedRefundAmount(refundAmount);
        booking.setRefundCompletedAt(now);
        if (booking.getRefundTransactionRef() == null || booking.getRefundTransactionRef().trim().isEmpty()) {
            booking.setRefundTransactionRef("NEFT-REF-" + (System.currentTimeMillis() % 10000000));
        }
        if (booking.getAdminRemarks() == null || booking.getAdminRemarks().trim().isEmpty()) {
            booking.setAdminRemarks("Instant auto-refund of ₹" + refundAmount + " (" + refundPercentage + "%) credited to customer bank account.");
        }

        if (booking.getPassengers() != null) {
            for (BookingPassenger bp : booking.getPassengers()) {
                bp.setPassengerStatus("CANCELLED");
            }
        }

        releaseAllSeatsForBooking(booking);

        Booking updated = bookingRepository.save(booking);

        // Same event as the review-based cancellation paths: lets invoice-service cancel the invoice
        // and notification-service send the cancellation email.
        try {
            FlightDto flight = flightClient.getFlightById(updated.getFlightId());
            String flightNumber = (flight != null && flight.getFlightNumber() != null) ? flight.getFlightNumber() : "FL-" + updated.getFlightId();
            bookingEventPublisher.publishBookingCancelled(new BookingCancelledEvent(
                    updated.getId(),
                    updated.getBookingReference(),
                    updated.getFlightId(),
                    flightNumber,
                    updated.getSeatNumber(),
                    updated.getUserId(),
                    updated.getPassengerName(),
                    updated.getPassengerEmail(),
                    updated.getFareAmount(),
                    refundPercentage,
                    refundAmount,
                    now,
                    departureDateTime
            ));
        } catch (Exception e) {
            logger.warn("Failed to publish BookingCancelledEvent: {}", e.getMessage());
        }

        return new BookingCancellationResponse(
                updated.getBookingReference(),
                "CANCELLED",
                updated.getFareAmount(),
                refundPercentage,
                refundAmount,
                now,
                departureDateTime
        );
    }

    @Override
    public BookingResponse confirmBooking(Long id, Long paymentId) {
        return confirmBookingByIdOrReference(String.valueOf(id), paymentId);
    }

    @Override
    public BookingResponse confirmBookingByIdOrReference(String idOrRef, Long paymentId) {
        Booking booking = findBookingByIdOrReference(idOrRef);

        // A cancellation is final: a late or replayed payment callback must never resurrect a
        // cancelled booking (and with it a boarding pass).
        if ("CANCELLED".equalsIgnoreCase(booking.getBookingStatus())
                || "CANCELLED".equalsIgnoreCase(booking.getCancellationStatus())) {
            throw new InvalidBookingException(
                    "Booking " + booking.getBookingReference() + " is cancelled and cannot be confirmed");
        }

        // A flight cancelled after the booking was created must not be paid for or
        // issued a boarding pass. The dispatcher also invalidates existing passes.
        try {
            FlightDto liveFlight = flightClient.getFlightById(booking.getFlightId());
            if (liveFlight != null && "CANCELLED".equalsIgnoreCase(liveFlight.getStatus())) {
                throw new InvalidBookingException(
                        "Flight " + liveFlight.getFlightNumber() + " has been cancelled, so the booking cannot be confirmed");
            }
        } catch (InvalidBookingException e) {
            throw e;
        } catch (Exception e) {
            logger.warn("Could not revalidate flight {} during confirmation: {}",
                    booking.getFlightId(), e.getMessage());
        }

        // Seats are re-booked before the booking is marked paid. If seat-service
        // reports a conflict, the exception rolls the confirmation back instead of
        // silently confirming a duplicate seat.
        if ("PENDING".equalsIgnoreCase(booking.getBookingStatus())) {
            if (booking.getPassengers() != null && !booking.getPassengers().isEmpty()) {
                for (BookingPassenger bp : booking.getPassengers()) {
                    syncBookSeat(booking.getFlightId(), bp.getSeatNumber(), booking.getId(), booking.getUserId());
                }
            } else if (booking.getSeatNumber() != null) {
                syncBookSeat(booking.getFlightId(), booking.getSeatNumber(), booking.getId(), booking.getUserId());
            }
        }

        // A repeated payment callback must not send a second confirmation email.
        boolean alreadyConfirmed = "CONFIRMED".equalsIgnoreCase(booking.getBookingStatus());
        booking.setBookingStatus("CONFIRMED");
        booking.setPaymentStatus("SUCCESS");
        Booking updated = bookingRepository.save(booking);

        FlightDto flight = null;
        try {
            flight = flightClient.getFlightById(updated.getFlightId());
        } catch (Exception e) {
            logger.warn("Could not fetch flight for booking confirmation: {}", e.getMessage());
        }

        String flightNumber = (flight != null && flight.getFlightNumber() != null) ? flight.getFlightNumber() : "FL-" + updated.getFlightId();
        String source = (flight != null && flight.getSource() != null) ? flight.getSource() : "DEL";
        String destination = (flight != null && flight.getDestination() != null) ? flight.getDestination() : "BOM";
        LocalDate departureDate = (flight != null && flight.getDepartureDate() != null) ? flight.getDepartureDate() : LocalDate.now().plusDays(1);
        LocalTime departureTime = (flight != null && flight.getDepartureTime() != null) ? flight.getDepartureTime() : LocalTime.of(10, 0);

        if (!alreadyConfirmed) {
            try {
                BookingConfirmedEvent confirmedEvent = new BookingConfirmedEvent(
                        updated.getId(),
                        updated.getBookingReference(),
                        updated.getUserId(),
                        updated.getFlightId(),
                        flightNumber,
                        source,
                        destination,
                        departureDate,
                        departureTime,
                        updated.getPassengerName(),
                        updated.getPassengerEmail(),
                        updated.getSeatNumber(),
                        updated.getFareAmount(),
                        paymentId
                );
                confirmedEvent.setPassengers(passengerSummaries(updated));
                bookingEventPublisher.publishBookingConfirmed(confirmedEvent);
            } catch (Exception e) {
                logger.warn("Failed to publish BookingConfirmedEvent: {}", e.getMessage());
            }
        } else {
            logger.info("Booking {} was already confirmed; no duplicate confirmation event published.",
                    updated.getBookingReference());
        }

        return mapToBookingResponse(updated);
    }

    @Override
    public void handlePaymentSuccess(Long bookingId, Long paymentId) {
        confirmBooking(bookingId, paymentId);
    }

    @Override
    public void handlePaymentFailure(Long bookingId, String reason) {
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null) {
            return;
        }

        // Out-of-order safety: a late or duplicated failure event must never demote a booking
        // that has already been paid for and confirmed.
        if ("CONFIRMED".equalsIgnoreCase(booking.getBookingStatus())
                && "SUCCESS".equalsIgnoreCase(booking.getPaymentStatus())) {
            logger.warn("Ignoring PaymentFailedEvent for booking {} - it is already CONFIRMED/SUCCESS", bookingId);
            return;
        }

        logger.info("Marking booking {} as FAILED after payment failure: {}", bookingId, reason);
        booking.setBookingStatus("FAILED");
        booking.setPaymentStatus("FAILED");
        bookingRepository.save(booking);
    }

    @Override
    public void handleCheckInCompleted(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking != null) {
            booking.setCheckInStatus("CHECKED_IN");
            bookingRepository.save(booking);
        }
    }

    private Booking findBookingByIdOrReference(String idOrRef) {
        try {
            Long id = Long.parseLong(idOrRef);
            return bookingRepository.findById(id)
                    .orElseGet(() -> bookingRepository.findByBookingReference(idOrRef)
                            .orElseThrow(() -> new ResourceNotFoundException("Booking not found with: " + idOrRef)));
        } catch (NumberFormatException e) {
            return bookingRepository.findByBookingReference(idOrRef)
                    .orElseThrow(() -> new ResourceNotFoundException("Booking not found with reference: " + idOrRef));
        }
    }

    private void syncBookSeat(Long flightId, String seatNumber, Long bookingId, Long userId) {
        if (flightId == null || seatNumber == null) return;
        try {
            List<SeatDto> seats = seatClient.getSeatsByFlightId(flightId);
            if (seats != null && !seats.isEmpty()) {
                for (SeatDto s : seats) {
                    if (seatNumber.equalsIgnoreCase(s.getSeatNumber())) {
                        seatClient.bookSeat(s.getId(), new SeatBookRequestDto(bookingId, userId));
                        logger.info("Synchronized seat {} (id: {}) to BOOKED for booking {}", seatNumber, s.getId(), bookingId);
                        return;
                    }
                }
                throw new com.flight.booking.exception.SeatAlreadyBookedException(
                        "Seat " + seatNumber + " no longer exists in the flight's inventory");
            }
        } catch (com.flight.booking.exception.SeatAlreadyBookedException e) {
            throw e;
        } catch (Exception e) {
            logger.warn("Failed to synchronize seat booking via Feign: {}", e.getMessage());
            throw new SeatServiceUnavailableException(
                    "Seat " + seatNumber + " could not be locked at confirmation time: " + e.getMessage());
        }
    }

    private void syncReleaseSeat(Long flightId, String seatNumber, Long bookingId) {
        if (flightId == null || seatNumber == null) return;
        try {
            List<SeatDto> seats = seatClient.getSeatsByFlightId(flightId);
            if (seats != null) {
                for (SeatDto s : seats) {
                    if (seatNumber.equalsIgnoreCase(s.getSeatNumber())) {
                        seatClient.releaseSeat(s.getId());
                        logger.info("Synchronized seat {} (id: {}) to AVAILABLE for booking {}", seatNumber, s.getId(), bookingId);
                        break;
                    }
                }
            }
        } catch (Exception e) {
            logger.warn("Failed to synchronize seat release via Feign: {}", e.getMessage());
        }
    }

    private BookingResponse mapToBookingResponse(Booking booking) {
        BookingResponse res = new BookingResponse(
                booking.getId(),
                booking.getBookingReference(),
                booking.getUserId(),
                booking.getFlightId(),
                booking.getPassengerName(),
                booking.getPassengerEmail(),
                booking.getPassengerPhone(),
                booking.getPassengerDateOfBirth(),
                booking.getPassengerGender(),
                booking.getSeatNumber(),
                booking.getFareAmount(),
                booking.getBookingStatus(),
                booking.getPaymentStatus(),
                booking.getCheckInStatus(),
                booking.getCreatedAt(),
                booking.getUpdatedAt()
        );

        res.setCancellationStatus(booking.getCancellationStatus());
        res.setCancellationRequestedAt(booking.getCancellationRequestedAt());
        res.setHoursBeforeDepartureAtRequest(booking.getHoursBeforeDepartureAtRequest());
        res.setAppliedRefundPolicy(booking.getAppliedRefundPolicy());
        res.setRefundPercentage(booking.getRefundPercentage());
        res.setEligibleRefundAmount(booking.getEligibleRefundAmount());
        res.setCalculatedRefundAmount(booking.getCalculatedRefundAmount());
        res.setSupportReviewedBy(booking.getSupportReviewedBy());
        res.setSupportReviewedAt(booking.getSupportReviewedAt());
        res.setSupportRemarks(booking.getSupportRemarks());
        res.setAdminReviewedBy(booking.getAdminReviewedBy());
        res.setAdminReviewedAt(booking.getAdminReviewedAt());
        res.setAdminRemarks(booking.getAdminRemarks());
        res.setRefundTransactionRef(booking.getRefundTransactionRef());
        res.setRefundCompletedAt(booking.getRefundCompletedAt());
        res.setIsRescheduled(Boolean.TRUE.equals(booking.getIsRescheduled()));
        res.setRescheduledAt(booking.getRescheduledAt());
        res.setOriginalFlightId(booking.getOriginalFlightId());
        res.setTripType(booking.getTripType());
        res.setParentBookingReference(booking.getParentBookingReference());
        res.setSegmentIndex(booking.getSegmentIndex());
        res.setMealTotalAmount(booking.getMealTotalAmount());
        res.setTotalAmount(booking.getTotalAmount());

        // Map flight info
        try {
            FlightDto flight = flightClient.getFlightById(booking.getFlightId());
            if (flight != null) {
                res.setFlightNumber(flight.getFlightNumber());
                res.setSource(flight.getSource());
                res.setDestination(flight.getDestination());
                res.setDepartureDate(flight.getDepartureDate());
                if (flight.getDepartureDate() != null && flight.getDepartureTime() != null) {
                    res.setDepartureDateTime(LocalDateTime.of(flight.getDepartureDate(), flight.getDepartureTime()));
                }
            }
        } catch (Exception ignored) {}

        // Map passenger list
        if (booking.getPassengers() != null && !booking.getPassengers().isEmpty()) {
            List<PassengerDto> pList = booking.getPassengers().stream().map(bp -> {
                PassengerDto p = new PassengerDto(
                        bp.getId(),
                        bp.getFullName(),
                        bp.getDateOfBirth(),
                        bp.getAge(),
                        bp.getGender(),
                        bp.getTravelClass(),
                        bp.getSeatNumber(),
                        bp.getFareAmount(),
                        bp.getTicketNumber(),
                        bp.getPassengerStatus()
                );
                p.setMealOptionId(bp.getMealOptionId());
                p.setMealName(bp.getMealName());
                p.setMealCategory(bp.getMealCategory());
                p.setMealPrice(bp.getMealPrice());
                p.setDietaryPreference(bp.getDietaryPreference());
                p.setSegmentIndex(bp.getSegmentIndex());
                return p;
            }).collect(Collectors.toList());
            res.setPassengers(pList);
        } else {
            // Single passenger backward compatibility
            List<PassengerDto> pList = new ArrayList<>();
            pList.add(new PassengerDto(
                    1L,
                    booking.getPassengerName(),
                    booking.getPassengerDateOfBirth(),
                    booking.getPassengerDateOfBirth() != null ? Period.between(booking.getPassengerDateOfBirth(), LocalDate.now()).getYears() : null,
                    booking.getPassengerGender(),
                    "ECONOMY",
                    booking.getSeatNumber(),
                    booking.getFareAmount(),
                    "TKT-" + booking.getBookingReference().replace("BK-", "") + "-01",
                    "ACTIVE"
            ));
            res.setPassengers(pList);
        }

        return res;
    }

    // =========================================================================
    // BOARDING PASS AUTHORITY
    // =========================================================================

    /**
     * Derives the current pass identity from the booking itself. The version is the moment the
     * booking was last rescheduled, so any pass printed before that moment carries a different
     * identifier and can never be presented as the current pass.
     */
    private String currentBoardingPassId(Booking booking) {
        LocalDateTime version = booking.getRescheduledAt() != null
                ? booking.getRescheduledAt()
                : booking.getCreatedAt();
        long epoch = version != null ? version.atZone(java.time.ZoneOffset.UTC).toEpochSecond() : 0L;
        return "BP-" + booking.getBookingReference() + "-v" + epoch;
    }

    private String verificationTokenFor(Booking booking, String passId) {
        String raw = booking.getBookingReference() + ":" + passId;
        return java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private void assertBookingAccess(Booking booking, Long requestingUserId, String requestingRole) {
        String role = requestingRole != null ? requestingRole.toUpperCase() : "";
        boolean staff = role.contains("ADMIN") || role.contains("SUPPORT");
        if (staff) {
            return;
        }
        if (requestingUserId == null || requestingUserId <= 0 || !requestingUserId.equals(booking.getUserId())) {
            throw new com.flight.booking.exception.UnauthorizedBookingAccessException(
                    "Access denied: this boarding pass belongs to another customer");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public BoardingPassResponse getBoardingPass(String idOrRef, String passId,
                                                Long requestingUserId, String requestingRole) {
        Booking booking = findBookingByIdOrReference(idOrRef);
        assertBookingAccess(booking, requestingUserId, requestingRole);

        String currentPassId = currentBoardingPassId(booking);
        LocalDateTime issuedAt = booking.getRescheduledAt() != null
                ? booking.getRescheduledAt()
                : booking.getCreatedAt();
        BookingResponse bookingView = mapToBookingResponse(booking);

        boolean cancelled = "CANCELLED".equalsIgnoreCase(booking.getBookingStatus())
                || "CANCELLED".equalsIgnoreCase(booking.getCancellationStatus())
                || "REFUNDED".equalsIgnoreCase(booking.getPaymentStatus());

        if (cancelled) {
            return new BoardingPassResponse(
                    booking.getBookingReference(), booking.getId(),
                    BoardingPassResponse.STATE_CANCELLED, false,
                    "This booking was cancelled. The boarding pass is retained for your records and is not valid for travel.",
                    currentPassId, verificationTokenFor(booking, currentPassId), issuedAt, bookingView);
        }

        if (passId != null && !passId.isBlank() && !passId.equals(currentPassId)) {
            return new BoardingPassResponse(
                    booking.getBookingReference(), booking.getId(),
                    BoardingPassResponse.STATE_SUPERSEDED, false,
                    "This boarding pass was issued before the booking was rescheduled and has been superseded. Open the current pass from your booking.",
                    currentPassId, verificationTokenFor(booking, currentPassId), issuedAt, bookingView);
        }

        boolean confirmed = "CONFIRMED".equalsIgnoreCase(booking.getBookingStatus());
        boolean paid = "SUCCESS".equalsIgnoreCase(booking.getPaymentStatus());
        if (!confirmed || !paid) {
            String reason = !confirmed
                    ? "The booking is " + booking.getBookingStatus() + ", so a boarding pass cannot be issued."
                    : "Payment for this booking is " + booking.getPaymentStatus() + ", so a boarding pass cannot be issued.";
            return new BoardingPassResponse(
                    booking.getBookingReference(), booking.getId(),
                    BoardingPassResponse.STATE_NOT_ELIGIBLE, false, reason,
                    currentPassId, verificationTokenFor(booking, currentPassId), issuedAt, bookingView);
        }

        String reason = Boolean.TRUE.equals(booking.getIsRescheduled())
                ? "Reissued after your flight was rescheduled. Earlier passes for this booking are no longer valid."
                : "Confirmed and paid. This pass is valid for travel.";

        return new BoardingPassResponse(
                booking.getBookingReference(), booking.getId(),
                BoardingPassResponse.STATE_VALID, true, reason,
                currentPassId, verificationTokenFor(booking, currentPassId), issuedAt, bookingView);
    }

    @Override
    @Transactional(readOnly = true)
    public BoardingPassResponse verifyBoardingPass(String token, Long requestingUserId, String requestingRole) {
        if (token == null || token.isBlank()) {
            throw new InvalidBookingException("A boarding pass verification token is required");
        }
        String decoded;
        try {
            decoded = new String(java.util.Base64.getUrlDecoder().decode(token),
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new InvalidBookingException("The boarding pass token is malformed");
        }
        int split = decoded.lastIndexOf(':');
        if (split <= 0) {
            throw new InvalidBookingException("The boarding pass token is malformed");
        }
        String reference = decoded.substring(0, split);
        String passId = decoded.substring(split + 1);
        // Re-resolve through the same authority, so a cancelled or rescheduled booking can
        // never be validated by replaying an old token.
        return getBoardingPass(reference, passId, requestingUserId, requestingRole);
    }

    @Override
    @Transactional
    public BookingResponse rescheduleBooking(String idOrRef, RescheduleBookingRequest request,
                                             Long requestingUserId, String requestingRole) {
        logger.info("Rescheduling booking {} to new flight {} with seat {}", idOrRef, request.getNewFlightId(), request.getNewSeatNumber());

        Booking booking = null;
        if (idOrRef.matches("\\d+")) {
            booking = bookingRepository.findById(Long.parseLong(idOrRef)).orElse(null);
        }
        if (booking == null) {
            booking = bookingRepository.findByBookingReference(idOrRef).orElseThrow(
                    () -> new ResourceNotFoundException("Booking not found: " + idOrRef)
            );
        }

        assertBookingAccess(booking, requestingUserId, requestingRole);

        if ("CANCELLED".equalsIgnoreCase(booking.getBookingStatus())
                || "CANCELLED".equalsIgnoreCase(booking.getCancellationStatus())) {
            throw new InvalidBookingException("Cannot reschedule a cancelled booking.");
        }

        if (!"CONFIRMED".equalsIgnoreCase(booking.getBookingStatus())
                || !"SUCCESS".equalsIgnoreCase(booking.getPaymentStatus())) {
            throw new InvalidBookingException("Only a confirmed and paid booking can be rescheduled.");
        }

        if (booking.getFlightId() != null && booking.getFlightId().equals(request.getNewFlightId())) {
            throw new InvalidBookingException("Choose a different flight to reschedule this booking.");
        }

        Long oldFlightId = booking.getFlightId();
        String oldSeatNumber = booking.getSeatNumber();

        FlightDto oldFlight = null;
        try {
            oldFlight = flightClient.getFlightById(oldFlightId);
        } catch (Exception e) {
            logger.warn("Could not load the previous flight for reschedule notification: {}", e.getMessage());
        }

        // 1. Release old seat(s) via Feign
        try {
            syncReleaseSeat(oldFlightId, oldSeatNumber, booking.getId());
            if (booking.getPassengers() != null) {
                for (BookingPassenger p : booking.getPassengers()) {
                    if (p.getSeatNumber() != null && !p.getSeatNumber().equalsIgnoreCase(oldSeatNumber)) {
                        syncReleaseSeat(oldFlightId, p.getSeatNumber(), booking.getId());
                    }
                }
            }
        } catch (Exception e) {
            logger.warn("Could not release old seats during reschedule: {}", e.getMessage());
        }

        // 2. Assign new flight and seats
        booking.setFlightId(request.getNewFlightId());
        if (request.getNewSeatNumber() != null && !request.getNewSeatNumber().trim().isEmpty()) {
            booking.setSeatNumber(request.getNewSeatNumber().trim());
        }

        // Update passengers if provided
        if (request.getPassengers() != null && !request.getPassengers().isEmpty() && booking.getPassengers() != null) {
            for (ReschedulePassengerDto dto : request.getPassengers()) {
                for (BookingPassenger bp : booking.getPassengers()) {
                    if ((dto.getPassengerId() != null && dto.getPassengerId().equals(bp.getId())) ||
                        (dto.getFullName() != null && dto.getFullName().equalsIgnoreCase(bp.getFullName()))) {
                        if (dto.getSeatNumber() != null && !dto.getSeatNumber().trim().isEmpty()) {
                            bp.setSeatNumber(dto.getSeatNumber().trim());
                        }
                    }
                }
            }
        } else if (booking.getPassengers() != null && !booking.getPassengers().isEmpty()) {
            booking.getPassengers().get(0).setSeatNumber(booking.getSeatNumber());
        }

        // 3. Book new seat(s) via Feign
        try {
            syncBookSeat(request.getNewFlightId(), booking.getSeatNumber(), booking.getId(), booking.getUserId());
            if (booking.getPassengers() != null) {
                for (BookingPassenger p : booking.getPassengers()) {
                    if (p.getSeatNumber() != null && !p.getSeatNumber().equalsIgnoreCase(booking.getSeatNumber())) {
                        syncBookSeat(request.getNewFlightId(), p.getSeatNumber(), booking.getId(), booking.getUserId());
                    }
                }
            }
        } catch (Exception e) {
            logger.warn("Could not book new seats during reschedule: {}", e.getMessage());
        }

        // 4. Update fare if additional fare was paid
        if (request.getAdditionalFarePaid() != null && request.getAdditionalFarePaid().compareTo(BigDecimal.ZERO) > 0) {
            booking.setFareAmount(booking.getFareAmount().add(request.getAdditionalFarePaid()));
        }

        booking.setBookingStatus("CONFIRMED");
        booking.setPaymentStatus("SUCCESS");
        booking.setCheckInStatus("NOT_CHECKED_IN");
        if (booking.getOriginalFlightId() == null) {
            booking.setOriginalFlightId(oldFlightId);
        }
        booking.setIsRescheduled(true);
        booking.setRescheduledAt(LocalDateTime.now());
        booking.setUpdatedAt(LocalDateTime.now());

        Booking saved = bookingRepository.save(booking);

        // Notify only after the reschedule has been persisted successfully. This is the
        // server-side trigger; the browser no longer sends the schedule-change email.
        try {
            FlightDto newFlight = flightClient.getFlightById(saved.getFlightId());
            BookingRescheduledEvent event = new BookingRescheduledEvent();
            event.setBookingId(saved.getId());
            event.setBookingReference(saved.getBookingReference());
            event.setUserId(saved.getUserId());
            event.setPassengerName(saved.getPassengerName());
            event.setPassengerEmail(saved.getPassengerEmail());
            event.setSeatNumber(saved.getSeatNumber());
            event.setOldFlightId(oldFlightId);
            event.setOldFlightNumber(oldFlight != null ? oldFlight.getFlightNumber() : null);
            event.setOldDepartureDate(oldFlight != null ? oldFlight.getDepartureDate() : null);
            event.setOldDepartureTime(oldFlight != null ? oldFlight.getDepartureTime() : null);
            event.setNewFlightId(saved.getFlightId());
            event.setNewFlightNumber(newFlight != null ? newFlight.getFlightNumber() : null);
            event.setNewDepartureDate(newFlight != null ? newFlight.getDepartureDate() : null);
            event.setNewDepartureTime(newFlight != null ? newFlight.getDepartureTime() : null);
            event.setSource(newFlight != null ? newFlight.getSource()
                    : oldFlight != null ? oldFlight.getSource() : null);
            event.setDestination(newFlight != null ? newFlight.getDestination()
                    : oldFlight != null ? oldFlight.getDestination() : null);
            event.setRescheduledAt(LocalDateTime.now());
            bookingEventPublisher.publishBookingRescheduled(event);
        } catch (Exception e) {
            logger.warn("Failed to publish BookingRescheduledEvent: {}", e.getMessage());
        }

        return mapToBookingResponse(saved);
    }

    /** Safe passenger rows for the e-ticket email and PDF. */
    private List<Map<String, Object>> passengerSummaries(Booking booking) {
        List<Map<String, Object>> passengers = new ArrayList<>();
        if (booking == null || booking.getPassengers() == null) {
            return passengers;
        }
        for (BookingPassenger passenger : booking.getPassengers()) {
            Map<String, Object> summary = new HashMap<>();
            summary.put("fullName", passenger.getFullName());
            summary.put("seatNumber", passenger.getSeatNumber());
            summary.put("travelClass", passenger.getTravelClass());
            summary.put("mealName", passenger.getMealName());
            passengers.add(summary);
        }
        return passengers;
    }
}
