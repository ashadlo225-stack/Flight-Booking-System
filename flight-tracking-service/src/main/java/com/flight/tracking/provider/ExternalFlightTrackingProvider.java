package com.flight.tracking.provider;

import com.flight.tracking.dto.LocationUpdateDTO;
import com.flight.tracking.entity.FlightTracking;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component("externalFlightTrackingProvider")
public class ExternalFlightTrackingProvider implements FlightTrackingProvider {

    @Override
    public LocationUpdateDTO fetchLiveLocation(FlightTracking flightTracking) {
        // Placeholder integration for aviation radar API (e.g. FlightAware / OpenSky Network)
        Double lat = flightTracking.getLatitude() != null ? flightTracking.getLatitude() : 12.9716;
        Double lon = flightTracking.getLongitude() != null ? flightTracking.getLongitude() : 77.5946;
        Integer alt = flightTracking.getAltitude() != null ? flightTracking.getAltitude() : 32000;
        Integer spd = flightTracking.getSpeed() != null ? flightTracking.getSpeed() : 840;
        Integer hdg = flightTracking.getHeading() != null ? flightTracking.getHeading() : 125;

        return new LocationUpdateDTO(lat, lon, alt, spd, hdg, LocalDateTime.now());
    }

    @Override
    public String getProviderName() {
        return "EXTERNAL_AVIATION_RADAR_PROVIDER";
    }
}
