package com.flight.checkin.service;

import com.flight.checkin.client.BookingClient;
import com.flight.checkin.dto.*;
import com.flight.checkin.entity.CheckIn;
import com.flight.checkin.exception.InvalidCheckInException;
import com.flight.checkin.exception.ResourceNotFoundException;
import com.flight.checkin.integration.BookingDetails;
import com.flight.checkin.integration.BookingFlightService;
import com.flight.checkin.messaging.CheckInCompletedEvent;
import com.flight.checkin.messaging.CheckInEventPublisher;
import com.flight.checkin.repository.CheckInRepository;
import com.flight.checkin.security.UserPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
public class CheckInServiceImpl implements CheckInService {

    private static final Logger logger = LoggerFactory.getLogger(CheckInServiceImpl.class);

    @Autowired
    private CheckInRepository checkInRepository;

    @Autowired
    private BookingFlightService bookingFlightService;

    @Autowired
    private CheckInEventPublisher checkInEventPublisher;

    @Autowired
    private BookingClient bookingClient;

    @Override
    @Transactional(readOnly = true)
    public EligibilityResponse checkEligibility(String bookingId, String passengerId, String flightId, UserPrincipal principal) {
        logger.info("Checking check-in eligibility for booking: {}, passenger: {}, flight: {}, user: {}",
                bookingId, passengerId, flightId, principal != null ? principal.getEmail() : "anonymous");

        try {
            boolean isCustomer = principal != null && principal.isCustomer();
            String userEmail = principal != null ? principal.getEmail() : null;

            // 1. Validate booking & flight existence, ownership, status, payment, departure time, and checkin window
            bookingFlightService.validateEligibility(bookingId, passengerId, flightId, userEmail, isCustomer);

            // 2. Validate if already checked in
            boolean alreadyCheckedIn = checkInRepository.existsByBookingIdAndPassengerIdAndStatus(
                    bookingId, passengerId, "CHECKED_IN");
            if (alreadyCheckedIn) {
                return new EligibilityResponse(false, bookingId, passengerId, flightId,
                        "Passenger is already checked in for this booking");
            }

            return new EligibilityResponse(true, bookingId, passengerId, flightId,
                    "Passenger is eligible for check-in");

        } catch (Exception ex) {
            logger.warn("Eligibility check failed: {}", ex.getMessage());
            return new EligibilityResponse(false, bookingId, passengerId, flightId, ex.getMessage());
        }
    }

    @Override
    public CheckInResponse createCheckIn(CheckInRequest request, UserPrincipal principal) {
        logger.info("Processing check-in request for booking: {}, passenger: {}, flight: {}",
                request.getBookingId(), request.getPassengerId(), request.getFlightId());

        // 1. Check if already checked in. A check-in for a different flight means the booking was
        //    rescheduled: the old pass is void, so the stale row is closed and the passenger may
        //    check in again for the new flight.
        Optional<CheckIn> existingCheckIn = checkInRepository
                .findByBookingIdAndPassengerId(request.getBookingId(), request.getPassengerId());
        if (existingCheckIn.isPresent() && "CHECKED_IN".equalsIgnoreCase(existingCheckIn.get().getStatus())) {
            CheckIn previous = existingCheckIn.get();
            if (request.getFlightId() != null
                    && !request.getFlightId().equalsIgnoreCase(previous.getFlightId())) {
                previous.setStatus("CANCELLED");
                checkInRepository.save(previous);
                logger.info("Superseded check-in {} because booking {} moved from flight {} to {}",
                        previous.getCheckInReference(), request.getBookingId(),
                        previous.getFlightId(), request.getFlightId());
            } else {
                throw new InvalidCheckInException("Passenger is already checked in for booking ID: " + request.getBookingId());
            }
        }

        boolean isCustomer = principal != null && principal.isCustomer();
        String userEmail = principal != null ? principal.getEmail() : null;

        // 2. Validate eligibility and ownership
        bookingFlightService.validateEligibility(
                request.getBookingId(),
                request.getPassengerId(),
                request.getFlightId(),
                userEmail,
                isCustomer
        );

        BookingDetails booking = bookingFlightService.getBooking(request.getBookingId());
        String customerEmail = booking != null ? booking.getCustomerEmail() : userEmail;

        // 3. Generate identifiers
        String checkInRef = "CHK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String boardingPassId = "BP-" + (request.getBookingId().startsWith("BK") ? request.getBookingId().substring(2) : UUID.randomUUID().toString().substring(0, 4).toUpperCase());

        CheckIn checkIn = new CheckIn();
        checkIn.setCheckInReference(checkInRef);
        checkIn.setBookingId(request.getBookingId());
        checkIn.setPassengerId(request.getPassengerId());
        checkIn.setFlightId(request.getFlightId());
        checkIn.setSeatNumber(request.getSeatNumber().toUpperCase());
        checkIn.setBaggageCount(request.getBaggageCount() != null ? request.getBaggageCount() : 0);
        checkIn.setBaggageWeight(request.getBaggageWeight() != null ? request.getBaggageWeight() : 0.0);
        checkIn.setStatus("CHECKED_IN");
        checkIn.setCheckedInAt(LocalDateTime.now());
        checkIn.setBoardingPassId(boardingPassId);
        checkIn.setCustomerEmail(customerEmail);

        CheckIn saved = checkInRepository.save(checkIn);

        // 4. Notify Seat Service & Publish Event
        try {
            bookingFlightService.notifySeatCheckedIn(saved.getFlightId(), saved.getSeatNumber());
        } catch (Exception e) {
            logger.warn("Failed to notify seat service: {}", e.getMessage());
        }

        try {
            checkInEventPublisher.publishCheckInCompleted(new CheckInCompletedEvent(
                    saved.getId(),
                    saved.getCheckInReference(),
                    saved.getBookingId(),
                    saved.getPassengerId(),
                    saved.getFlightId(),
                    saved.getSeatNumber(),
                    saved.getBoardingPassId()
            ));
        } catch (Exception e) {
            logger.warn("Failed to publish CheckInCompletedEvent: {}", e.getMessage());
        }

        return mapToCheckInResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public CheckInResponse getCheckInById(Long id, UserPrincipal principal) {
        CheckIn checkIn = checkInRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Check-in record not found with ID: " + id));

        verifyOwnership(checkIn, principal);
        return mapToCheckInResponse(checkIn);
    }

    @Override
    @Transactional(readOnly = true)
    public CheckInResponse getCheckInByBookingId(String bookingId, UserPrincipal principal) {
        CheckIn checkIn = checkInRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Check-in record not found for booking ID: " + bookingId));

        verifyOwnership(checkIn, principal);
        return mapToCheckInResponse(checkIn);
    }

    @Override
    @Transactional(readOnly = true)
    public CheckInResponse getCheckInByReference(String reference, UserPrincipal principal) {
        CheckIn checkIn = checkInRepository.findByCheckInReference(reference)
                .orElseThrow(() -> new ResourceNotFoundException("Check-in record not found with reference: " + reference));

        verifyOwnership(checkIn, principal);
        return mapToCheckInResponse(checkIn);
    }

    @Override
    public CheckInResponse updateCheckIn(Long id, CheckInRequest request, UserPrincipal principal) {
        CheckIn checkIn = checkInRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Check-in record not found with ID: " + id));

        verifyOwnership(checkIn, principal);

        if ("CANCELLED".equalsIgnoreCase(checkIn.getStatus())) {
            throw new InvalidCheckInException("Cannot update a cancelled check-in");
        }

        if (request.getSeatNumber() != null && !request.getSeatNumber().equalsIgnoreCase(checkIn.getSeatNumber())) {
            String oldSeat = checkIn.getSeatNumber();
            checkIn.setSeatNumber(request.getSeatNumber().toUpperCase());
            try {
                bookingFlightService.notifySeatReleased(checkIn.getFlightId(), oldSeat);
                bookingFlightService.notifySeatCheckedIn(checkIn.getFlightId(), checkIn.getSeatNumber());
            } catch (Exception e) {
                logger.warn("Failed to update seat in Seat Service: {}", e.getMessage());
            }
        }

        if (request.getBaggageCount() != null) {
            checkIn.setBaggageCount(request.getBaggageCount());
        }
        if (request.getBaggageWeight() != null) {
            checkIn.setBaggageWeight(request.getBaggageWeight());
        }

        CheckIn updated = checkInRepository.save(checkIn);
        return mapToCheckInResponse(updated);
    }

    @Override
    public CheckInResponse completeCheckIn(Long id, UserPrincipal principal) {
        CheckIn checkIn = checkInRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Check-in record not found with ID: " + id));

        verifyOwnership(checkIn, principal);

        checkIn.setStatus("CHECKED_IN");
        if (checkIn.getCheckedInAt() == null) {
            checkIn.setCheckedInAt(LocalDateTime.now());
        }
        CheckIn saved = checkInRepository.save(checkIn);

        try {
            checkInEventPublisher.publishCheckInCompleted(new CheckInCompletedEvent(
                    saved.getId(),
                    saved.getCheckInReference(),
                    saved.getBookingId(),
                    saved.getPassengerId(),
                    saved.getFlightId(),
                    saved.getSeatNumber(),
                    saved.getBoardingPassId()
            ));
        } catch (Exception e) {
            logger.warn("Failed to publish CheckInCompletedEvent: {}", e.getMessage());
        }

        return mapToCheckInResponse(saved);
    }

    @Override
    public CheckInResponse updateSeat(Long id, SeatChangeRequest request, UserPrincipal principal) {
        CheckIn checkIn = checkInRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Check-in record not found with ID: " + id));

        verifyOwnership(checkIn, principal);

        if ("CANCELLED".equalsIgnoreCase(checkIn.getStatus())) {
            throw new InvalidCheckInException("Cannot change seat for a cancelled check-in");
        }

        String oldSeat = checkIn.getSeatNumber();
        checkIn.setSeatNumber(request.getSeatNumber().toUpperCase());
        CheckIn updated = checkInRepository.save(checkIn);

        try {
            bookingFlightService.notifySeatReleased(updated.getFlightId(), oldSeat);
            bookingFlightService.notifySeatCheckedIn(updated.getFlightId(), updated.getSeatNumber());
        } catch (Exception e) {
            logger.warn("Failed to update seat in Seat Service: {}", e.getMessage());
        }

        return mapToCheckInResponse(updated);
    }

    @Override
    public CheckInResponse updateBaggage(Long id, BaggageUpdateRequest request, UserPrincipal principal) {
        CheckIn checkIn = checkInRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Check-in record not found with ID: " + id));

        verifyOwnership(checkIn, principal);

        if ("CANCELLED".equalsIgnoreCase(checkIn.getStatus())) {
            throw new InvalidCheckInException("Cannot update baggage for a cancelled check-in");
        }

        checkIn.setBaggageCount(request.getBaggageCount());
        checkIn.setBaggageWeight(request.getBaggageWeight());
        CheckIn updated = checkInRepository.save(checkIn);

        return mapToCheckInResponse(updated);
    }

    @Override
    @Transactional(readOnly = true)
    public BoardingPassResponse getBoardingPass(Long id, UserPrincipal principal) {
        CheckIn checkIn = checkInRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Check-in record not found with ID: " + id));

        verifyOwnership(checkIn, principal);

        // A cancelled check-in never produces a usable pass.
        if ("CANCELLED".equalsIgnoreCase(checkIn.getStatus())) {
            throw new InvalidCheckInException("This boarding pass has been cancelled and is not valid for travel.");
        }

        // The booking is the source of truth. Re-read it on every pass request so a booking that
        // was cancelled, refunded or rescheduled after check-in can never keep a valid pass.
        BookingDto booking = resolveBooking(checkIn.getBookingId());
        if (booking != null) {
            if (!"CONFIRMED".equalsIgnoreCase(booking.getBookingStatus())) {
                throw new InvalidCheckInException("Boarding pass unavailable: booking status is "
                        + booking.getBookingStatus() + ".");
            }
            if (!"SUCCESS".equalsIgnoreCase(booking.getPaymentStatus())) {
                throw new InvalidCheckInException("Boarding pass unavailable: payment status is "
                        + booking.getPaymentStatus() + ".");
            }
            if (booking.getFlightId() != null
                    && !String.valueOf(booking.getFlightId()).equalsIgnoreCase(checkIn.getFlightId())) {
                // The booking was moved to a different flight: this pass belongs to the old one.
                throw new InvalidCheckInException(
                        "This boarding pass has been superseded because the booking was rescheduled. "
                        + "Open the current pass from your booking.");
            }
        }

        return new BoardingPassResponse(
                checkIn.getBoardingPassId(),
                checkIn.getBookingId(),
                checkIn.getPassengerId(),
                checkIn.getFlightId(),
                checkIn.getSeatNumber(),
                checkIn.getStatus(),
                checkIn.getCheckedInAt()
        );
    }

    private BookingDto resolveBooking(String bookingId) {
        if (bookingId == null || bookingId.isBlank()) {
            return null;
        }
        try {
            return bookingClient.getBookingById(Long.parseLong(bookingId.trim()));
        } catch (NumberFormatException notNumeric) {
            // Demonstration identifiers such as BK1001 are not numeric; the stored check-in row is
            // the only available authority for them.
            return null;
        } catch (Exception unavailable) {
            logger.warn("Could not verify booking {} before issuing a boarding pass: {}",
                    bookingId, unavailable.getMessage());
            throw new InvalidCheckInException(
                    "Boarding pass could not be verified with the booking service. Please try again.");
        }
    }

    @Override
    public CheckInResponse cancelCheckIn(Long id, UserPrincipal principal) {
        CheckIn checkIn = checkInRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Check-in record not found with ID: " + id));

        verifyOwnership(checkIn, principal);

        checkIn.setStatus("CANCELLED");
        CheckIn updated = checkInRepository.save(checkIn);

        try {
            bookingFlightService.notifySeatReleased(updated.getFlightId(), updated.getSeatNumber());
        } catch (Exception e) {
            logger.warn("Failed to notify seat release: {}", e.getMessage());
        }

        return mapToCheckInResponse(updated);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CheckInResponse> getAllCheckIns(UserPrincipal principal) {
        if (principal != null && principal.isCustomer()) {
            throw new AccessDeniedException("Access Denied: Customers are not permitted to list all check-in records");
        }

        return checkInRepository.findAll().stream()
                .map(this::mapToCheckInResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<CheckInResponse> getCheckInsByFlightId(String flightId, UserPrincipal principal) {
        if (principal != null && principal.isCustomer()) {
            throw new AccessDeniedException("Access Denied: Customers cannot view flight check-in manifests");
        }

        return checkInRepository.findByFlightId(flightId).stream()
                .map(this::mapToCheckInResponse)
                .collect(Collectors.toList());
    }

    private void verifyOwnership(CheckIn checkIn, UserPrincipal principal) {
        if (principal == null) {
            return;
        }

        // If customer, ensure email matches
        if (principal.isCustomer()) {
            if (checkIn.getCustomerEmail() != null && !checkIn.getCustomerEmail().equalsIgnoreCase(principal.getEmail())) {
                throw new AccessDeniedException("Access Denied: You do not have permission to access another customer's check-in record");
            }
        }
        // Staff roles (ADMIN, SUPPORT, AIRPORT_ADMIN, AIRCRAFT_COMPANY_ADMIN) have authorized access
    }

    private CheckInResponse mapToCheckInResponse(CheckIn checkIn) {
        return new CheckInResponse(
                checkIn.getId(),
                checkIn.getCheckInReference(),
                checkIn.getBookingId(),
                checkIn.getPassengerId(),
                checkIn.getFlightId(),
                checkIn.getSeatNumber(),
                checkIn.getBaggageCount(),
                checkIn.getBaggageWeight(),
                checkIn.getStatus(),
                checkIn.getCheckedInAt(),
                checkIn.getBoardingPassId()
        );
    }
}
