package com.flight.tracking.provider;

import com.flight.tracking.dto.LocationUpdateDTO;
import com.flight.tracking.entity.FlightTracking;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Component("mockFlightTrackingProvider")
public class MockFlightTrackingProvider implements FlightTrackingProvider {

    private static final Map<String, double[]> AIRPORT_COORDS = new HashMap<>();

    static {
        AIRPORT_COORDS.put("DEL", new double[]{28.5562, 77.1000});
        AIRPORT_COORDS.put("BOM", new double[]{19.0896, 72.8656});
        AIRPORT_COORDS.put("BLR", new double[]{13.1986, 77.7066});
        AIRPORT_COORDS.put("MAA", new double[]{12.9941, 80.1709});
        AIRPORT_COORDS.put("HYD", new double[]{17.2403, 78.4294});
        AIRPORT_COORDS.put("CJB", new double[]{11.0299, 77.0434});
        AIRPORT_COORDS.put("CCU", new double[]{22.6547, 88.4467});
        AIRPORT_COORDS.put("GOI", new double[]{15.3800, 73.8314});
        AIRPORT_COORDS.put("DXB", new double[]{25.2532, 55.3657});
        AIRPORT_COORDS.put("LHR", new double[]{51.4700, -0.4543});
        AIRPORT_COORDS.put("JFK", new double[]{40.6413, -73.7781});
    }

    @Override
    public LocationUpdateDTO fetchLiveLocation(FlightTracking flightTracking) {
        String origin = flightTracking.getOrigin() != null ? flightTracking.getOrigin().toUpperCase() : "DEL";
        String dest = flightTracking.getDestination() != null ? flightTracking.getDestination().toUpperCase() : "BOM";

        double[] origCoords = AIRPORT_COORDS.getOrDefault(origin, new double[]{28.5562, 77.1000});
        double[] destCoords = AIRPORT_COORDS.getOrDefault(dest, new double[]{19.0896, 72.8656});

        Double curLat = flightTracking.getLatitude();
        Double curLon = flightTracking.getLongitude();

        double nextLat;
        double nextLon;

        if (curLat == null || curLon == null) {
            // Start at 10% between origin and destination
            nextLat = origCoords[0] + (destCoords[0] - origCoords[0]) * 0.1;
            nextLon = origCoords[1] + (destCoords[1] - origCoords[1]) * 0.1;
        } else {
            // Step forward towards destination by 5%
            double deltaLat = (destCoords[0] - origCoords[0]) * 0.05;
            double deltaLon = (destCoords[1] - origCoords[1]) * 0.05;

            nextLat = curLat + deltaLat;
            nextLon = curLon + deltaLon;

            // Clamp if reaching destination
            if (Math.abs(nextLat - destCoords[0]) < Math.abs(deltaLat) ||
                Math.abs(nextLon - destCoords[1]) < Math.abs(deltaLon)) {
                nextLat = destCoords[0] - 0.02;
                nextLon = destCoords[1] - 0.02;
            }
        }

        // Calculate heading in degrees (0-360)
        double heading = calculateBearing(origCoords[0], origCoords[1], destCoords[0], destCoords[1]);
        int altitude = flightTracking.getAltitude() != null ? flightTracking.getAltitude() : 32000;
        int speed = flightTracking.getSpeed() != null ? flightTracking.getSpeed() : 840;

        return new LocationUpdateDTO(
                Math.round(nextLat * 10000.0) / 10000.0,
                Math.round(nextLon * 10000.0) / 10000.0,
                altitude,
                speed,
                (int) Math.round(heading),
                LocalDateTime.now()
        );
    }

    private double calculateBearing(double lat1, double lon1, double lat2, double lon2) {
        double phi1 = Math.toRadians(lat1);
        double phi2 = Math.toRadians(lat2);
        double deltaLambda = Math.toRadians(lon2 - lon1);

        double y = Math.sin(deltaLambda) * Math.cos(phi2);
        double x = Math.cos(phi1) * Math.sin(phi2) - Math.sin(phi1) * Math.cos(phi2) * Math.cos(deltaLambda);
        double theta = Math.atan2(y, x);
        double bearing = (Math.toDegrees(theta) + 360.0) % 360.0;
        return bearing;
    }

    @Override
    public String getProviderName() {
        return "MOCK_FLIGHT_TRACKING_PROVIDER";
    }
}
