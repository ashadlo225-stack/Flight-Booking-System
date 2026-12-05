package com.flight.tracking.provider;

import com.flight.tracking.dto.LocationUpdateDTO;
import com.flight.tracking.entity.FlightTracking;

public interface FlightTrackingProvider {

    LocationUpdateDTO fetchLiveLocation(FlightTracking flightTracking);

    String getProviderName();
}
