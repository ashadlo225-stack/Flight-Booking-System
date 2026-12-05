package com.flight.checkin.service;

import com.flight.checkin.dto.*;
import com.flight.checkin.security.UserPrincipal;

import java.util.List;

public interface CheckInService {

    EligibilityResponse checkEligibility(String bookingId, String passengerId, String flightId, UserPrincipal principal);

    CheckInResponse createCheckIn(CheckInRequest request, UserPrincipal principal);

    CheckInResponse getCheckInById(Long id, UserPrincipal principal);

    CheckInResponse getCheckInByBookingId(String bookingId, UserPrincipal principal);

    CheckInResponse getCheckInByReference(String reference, UserPrincipal principal);

    CheckInResponse updateCheckIn(Long id, CheckInRequest request, UserPrincipal principal);

    CheckInResponse completeCheckIn(Long id, UserPrincipal principal);

    CheckInResponse updateSeat(Long id, SeatChangeRequest request, UserPrincipal principal);

    CheckInResponse updateBaggage(Long id, BaggageUpdateRequest request, UserPrincipal principal);

    BoardingPassResponse getBoardingPass(Long id, UserPrincipal principal);

    CheckInResponse cancelCheckIn(Long id, UserPrincipal principal);

    List<CheckInResponse> getAllCheckIns(UserPrincipal principal);

    List<CheckInResponse> getCheckInsByFlightId(String flightId, UserPrincipal principal);
}
