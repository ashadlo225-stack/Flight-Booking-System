package com.flight.search.service;

import com.flight.search.client.FareClient;
import com.flight.search.client.FlightClient;
import com.flight.search.dto.FareDto;
import com.flight.search.dto.FlightDto;
import com.flight.search.dto.FlightSearchResult;
import com.flight.search.entity.FlightSearchIndex;
import com.flight.search.repository.FlightSearchRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@Transactional
public class SearchServiceImpl implements SearchService {

    private static final Logger logger = LoggerFactory.getLogger(SearchServiceImpl.class);

    @Autowired
    private FlightSearchRepository flightSearchRepository;

    @Autowired
    private FlightClient flightClient;

    @Autowired
    private FareClient fareClient;

    @Override
    @Transactional(readOnly = true)
    public List<FlightSearchResult> searchFlights(String source, String destination, LocalDate departureDate) {
        logger.info("Searching flights with criteria: source={}, destination={}, departureDate={}", source, destination, departureDate);

        // If index is empty, attempt initial sync
        if (flightSearchRepository.count() == 0) {
            try {
                syncFlightData();
            } catch (Exception e) {
                logger.warn("Initial sync failed: {}", e.getMessage());
            }
        }

        List<FlightSearchIndex> indices;

        if (source != null && destination != null && departureDate != null) {
            indices = flightSearchRepository.findBySourceIgnoreCaseAndDestinationIgnoreCaseAndDepartureDate(
                    source.trim(), destination.trim(), departureDate);
        } else if (source != null && destination != null) {
            indices = flightSearchRepository.findBySourceIgnoreCaseAndDestinationIgnoreCase(
                    source.trim(), destination.trim());
        } else if (source != null) {
            indices = flightSearchRepository.findBySourceIgnoreCase(source.trim());
        } else if (destination != null) {
            indices = flightSearchRepository.findByDestinationIgnoreCase(destination.trim());
        } else {
            indices = flightSearchRepository.findAll();
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime cutoff = now.plusHours(8);

        // One card per scheduled flight instance. The index is keyed by flight id, and this
        // map also protects the response if a repository ever returns the same row twice.
        Map<Long, FlightSearchIndex> unique = new LinkedHashMap<>();
        for (FlightSearchIndex idx : indices) {
            if (idx == null || idx.getFlightId() == null) {
                continue;
            }
            String status = idx.getStatus() != null ? idx.getStatus().toUpperCase() : "SCHEDULED";
            if ("CANCELLED".equals(status) || "COMPLETED".equals(status)) {
                continue;
            }
            if (idx.getAvailableSeats() == null || idx.getAvailableSeats() <= 0) {
                continue;
            }
            if (idx.getFare() == null || idx.getFare().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            if (idx.getDepartureDate() == null || idx.getDepartureTime() == null) {
                continue;
            }
            if (departureDate != null && !departureDate.equals(idx.getDepartureDate())) {
                continue;
            }
            LocalDateTime departure = LocalDateTime.of(idx.getDepartureDate(), idx.getDepartureTime());
            if (departure.isBefore(cutoff)) {
                continue;
            }
            unique.putIfAbsent(idx.getFlightId(), idx);
        }

        // Soonest departure first; the flight id is a deterministic tie-breaker when two
        // services leave at the same minute.
        return unique.values().stream()
                .sorted(java.util.Comparator
                        .comparing(FlightSearchIndex::getDepartureDate,
                                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()))
                        .thenComparing(FlightSearchIndex::getDepartureTime,
                                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()))
                        .thenComparing(FlightSearchIndex::getFlightId,
                                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                .map(this::mapToSearchResult)
                .collect(Collectors.toList());
    }

    @Override
    public void syncFlightData() {
        logger.info("Synchronizing flight search catalog from Flight and Fare services...");
        try {
            List<FlightDto> flights = flightClient.getAllFlights();
            if (flights != null) {
                for (FlightDto flight : flights) {
                    BigDecimal fareAmount = BigDecimal.ZERO;
                    try {
                        List<FareDto> fares = fareClient.getFaresByFlightId(flight.getId());
                        if (fares != null && !fares.isEmpty() && fares.get(0).getFinalFare() != null) {
                            fareAmount = fares.get(0).getFinalFare();
                        }
                    } catch (Exception e) {
                        logger.warn("Could not fetch fare for flightId {}: {}", flight.getId(), e.getMessage());
                    }

                    Optional<FlightSearchIndex> existing = flightSearchRepository.findByFlightId(flight.getId());
                    FlightSearchIndex index = existing.orElse(new FlightSearchIndex());
                    index.setFlightId(flight.getId());
                    index.setFlightNumber(flight.getFlightNumber());
                    index.setAirline(flight.getAirline());
                    index.setSource(flight.getSource());
                    index.setDestination(flight.getDestination());
                    index.setDepartureDate(flight.getDepartureDate());
                    index.setDepartureTime(flight.getDepartureTime());
                    index.setArrivalTime(flight.getArrivalTime());
                    index.setAvailableSeats(flight.getAvailableSeats());
                    index.setFare(fareAmount);
                    index.setStatus(flight.getStatus());

                    flightSearchRepository.save(index);
                }
            }
            logger.info("Successfully synced flight search index.");
        } catch (Exception e) {
            logger.error("Failed to sync flights: {}", e.getMessage());
        }
    }

    @Override
    public void updateOrIndexFlight(Long flightId) {
        try {
            FlightDto flight = flightClient.getFlightById(flightId);
            if (flight != null) {
                BigDecimal fareAmount = BigDecimal.ZERO;
                try {
                    List<FareDto> fares = fareClient.getFaresByFlightId(flight.getId());
                    if (fares != null && !fares.isEmpty() && fares.get(0).getFinalFare() != null) {
                        fareAmount = fares.get(0).getFinalFare();
                    }
                } catch (Exception e) {
                    logger.warn("Could not fetch fare for flightId {}: {}", flight.getId(), e.getMessage());
                }

                Optional<FlightSearchIndex> existing = flightSearchRepository.findByFlightId(flight.getId());
                FlightSearchIndex index = existing.orElse(new FlightSearchIndex());
                index.setFlightId(flight.getId());
                index.setFlightNumber(flight.getFlightNumber());
                index.setAirline(flight.getAirline());
                index.setSource(flight.getSource());
                index.setDestination(flight.getDestination());
                index.setDepartureDate(flight.getDepartureDate());
                index.setDepartureTime(flight.getDepartureTime());
                index.setArrivalTime(flight.getArrivalTime());
                index.setAvailableSeats(flight.getAvailableSeats());
                index.setFare(fareAmount);
                index.setStatus(flight.getStatus());

                flightSearchRepository.save(index);
            }
        } catch (Exception e) {
            logger.error("Failed to update index for flightId {}: {}", flightId, e.getMessage());
        }
    }

    @Override
    public void removeFlightFromIndex(Long flightId) {
        flightSearchRepository.deleteByFlightId(flightId);
    }

    private FlightSearchResult mapToSearchResult(FlightSearchIndex index) {
        FlightSearchResult res = new FlightSearchResult(
                index.getFlightId(),
                index.getFlightNumber(),
                index.getAirline(),
                index.getSource(),
                index.getDestination(),
                index.getDepartureDate(),
                index.getDepartureTime(),
                index.getArrivalTime(),
                index.getAvailableSeats(),
                index.getFare(),
                index.getStatus()
        );
        if (index.getDepartureDate() != null && index.getDepartureTime() != null) {
            java.time.LocalDateTime dep = index.getDepartureDate().atTime(index.getDepartureTime());
            java.time.LocalDateTime now = java.time.LocalDateTime.now();
            double hours = java.time.Duration.between(now, dep).toMinutes() / 60.0;
            res.setCutoffHoursRemaining(Math.round(hours * 10.0) / 10.0);
            boolean priced = index.getFare() != null && index.getFare().compareTo(BigDecimal.ZERO) > 0;
            String status = index.getStatus() != null ? index.getStatus().toUpperCase() : "";
            res.setBookable(hours >= 8.0
                    && priced
                    && !"CANCELLED".equals(status)
                    && !"COMPLETED".equals(status)
                    && (index.getAvailableSeats() != null && index.getAvailableSeats() > 0));
        } else {
            res.setBookable(true);
            res.setCutoffHoursRemaining(999.0);
        }
        return res;
    }
}
