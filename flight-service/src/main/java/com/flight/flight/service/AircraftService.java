package com.flight.flight.service;

import com.flight.flight.dto.AircraftPageResponse;
import com.flight.flight.dto.AircraftRequest;
import com.flight.flight.dto.AircraftResponse;

import java.util.List;

public interface AircraftService {
    AircraftResponse createAircraft(AircraftRequest request);
    List<AircraftResponse> getAllAircraft();

    AircraftPageResponse getAircraftPage(int page, int size, String search, String sort);
    AircraftResponse getAircraftById(Long id);
    AircraftResponse updateAircraft(Long id, AircraftRequest request);
    void deleteAircraft(Long id);
    AircraftResponse updateAircraftStatus(Long id, String status);
}
