package com.flight.flight.config;

import com.flight.flight.dto.WeeklyScheduleRequest;
import com.flight.flight.entity.Aircraft;
import com.flight.flight.entity.Flight;
import com.flight.flight.entity.MealOption;
import com.flight.flight.entity.WeeklyFlightSchedule;
import com.flight.flight.repository.AircraftRepository;
import com.flight.flight.repository.FlightRepository;
import com.flight.flight.repository.MealOptionRepository;
import com.flight.flight.repository.WeeklyFlightScheduleRepository;
import com.flight.flight.service.WeeklyScheduleService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.CommandLineRunner;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

/**
 * Demonstration data for the flight catalogue.
 *
 * <p>Every step is idempotent: records are matched by registration number, service number or
 * flight number before anything is created, so restarting the service never duplicates flights
 * and never overwrites an administrator's edits. Schedules are generated through the same
 * service the admin console uses, so a seeded instance is identical to a manually generated one.</p>
 */
@Configuration
public class FlightDataLoader {

    private static final Logger logger = LoggerFactory.getLogger(FlightDataLoader.class);

    /** The demonstration catalogue is published through the end of 2026. */
    public static final LocalDate SCHEDULE_END = LocalDate.of(2026, 12, 31);

    private static final String ALL_DAYS =
            "MONDAY,TUESDAY,WEDNESDAY,THURSDAY,FRIDAY,SATURDAY,SUNDAY";

    @Bean
    public CommandLineRunner loadSampleData(FlightRepository flightRepository,
                                            AircraftRepository aircraftRepository,
                                            MealOptionRepository mealOptionRepository,
                                            WeeklyFlightScheduleRepository scheduleRepository,
                                            WeeklyScheduleService weeklyScheduleService,
                                            ObjectProvider<DiscoveryClient> discoveryClient) {
        return args -> {
            awaitDownstreamServices(discoveryClient.getIfAvailable());
            seedAircraft(aircraftRepository);
            seedMeals(aircraftRepository, mealOptionRepository);
            seedBaseFlights(aircraftRepository, flightRepository);
            seedSchedules(aircraftRepository, scheduleRepository, weeklyScheduleService);
            seedSpecificDateFlights(aircraftRepository, flightRepository);
            seedOperationalFlights(aircraftRepository, flightRepository);
        };
    }

    // ---------------------------------------------------------------------
    // Startup ordering
    // ---------------------------------------------------------------------

    /** Services that must be registered before flights are created: each new flight publishes a
     *  fare (fare-service), an index entry (search-service) and seats (seat-service). */
    private static final List<String> DOWNSTREAM_SERVICES = List.of("FARE-SERVICE", "SEARCH-SERVICE", "SEAT-SERVICE");
    private static final long DOWNSTREAM_WAIT_MILLIS = 180_000L;
    private static final long DOWNSTREAM_POLL_MILLIS = 3_000L;

    /**
     * On a brand-new install every service starts at once. Seeding before fare/search/seat
     * service are reachable would create hundreds of flights with no fare and no search entry,
     * so wait (bounded) until they have registered with Eureka, then seed.
     */
    private void awaitDownstreamServices(DiscoveryClient discovery) {
        if (discovery == null) {
            return;
        }
        long deadline = System.currentTimeMillis() + DOWNSTREAM_WAIT_MILLIS;
        List<String> missing = missingServices(discovery);
        while (!missing.isEmpty() && System.currentTimeMillis() < deadline) {
            logger.info("Waiting for {} to register before seeding flights...", missing);
            try {
                Thread.sleep(DOWNSTREAM_POLL_MILLIS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            missing = missingServices(discovery);
        }
        if (missing.isEmpty()) {
            logger.info("Fare, search and seat services are available - seeding flights.");
        } else {
            logger.warn("Seeding without {} (not registered after {}s); run the fare backfill later.",
                    missing, DOWNSTREAM_WAIT_MILLIS / 1000);
        }
    }

    private List<String> missingServices(DiscoveryClient discovery) {
        return DOWNSTREAM_SERVICES.stream()
                .filter(id -> {
                    try {
                        return discovery.getInstances(id).isEmpty();
                    } catch (Exception e) {
                        return true;
                    }
                })
                .toList();
    }

    // ---------------------------------------------------------------------
    // Fleet
    // ---------------------------------------------------------------------
    private void seedAircraft(AircraftRepository aircraftRepository) {
        List<Aircraft> fleet = List.of(
                aircraft(null, "Airbus A320neo", "VT-SKY01", 180, "3-3", "Main short-haul narrowbody"),
                aircraft(null, "Boeing 737 MAX 8", "VT-SKY02", 189, "3-3", "Modern fuel-efficient jet"),
                aircraft(null, "Boeing 777-300ER", "VT-SKY03", 350, "3-4-3", "Wide-body high-capacity airliner"),
                aircraft(null, "Airbus A321neo", "VT-SKY04", 220, "3-3", "High-density domestic narrowbody"),
                aircraft(null, "Airbus A330-300", "VT-SKY05", 295, "2-4-2", "Medium long-haul twin aisle"),
                aircraft(null, "ATR 72-600", "VT-SKY06", 72, "2-2", "Regional turboprop for short sectors"),
                aircraft(null, "Boeing 787-9 Dreamliner", "VT-SKY07", 290, "3-3-3", "Long-haul composite airliner"),
                aircraft(null, "Airbus A320neo", "VT-SKY08", 186, "3-3", "Additional peak-season narrowbody")
        );

        int created = 0;
        for (Aircraft candidate : fleet) {
            if (!aircraftRepository.existsByRegistrationNumber(candidate.getRegistrationNumber())) {
                aircraftRepository.save(candidate);
                created++;
            }
        }
        if (created > 0) {
            logger.info("Seeded {} new aircraft (fleet total {}).", created, aircraftRepository.count());
        }
    }

    private Aircraft aircraft(Long id, String model, String registration, int capacity, String layout, String notes) {
        return new Aircraft(id, model, registration, capacity, layout, "SkyWings Airlines", "ACTIVE", notes);
    }

    // ---------------------------------------------------------------------
    // Catering
    // ---------------------------------------------------------------------
    private void seedMeals(AircraftRepository aircraftRepository, MealOptionRepository mealOptionRepository) {
        if (mealOptionRepository.count() > 0) {
            return;
        }
        logger.info("Seeding aircraft meal options...");
        List<Aircraft> fleet = aircraftRepository.findAll();
        Long ac1Id = fleet.size() > 0 ? fleet.get(0).getId() : null;
        Long ac2Id = fleet.size() > 1 ? fleet.get(1).getId() : null;

        MealOption m1 = new MealOption(null, ac1Id, "Airbus A320neo", "South Indian Royal Thali", "VEGETARIAN",
                "Steamed basmati rice, sambar, poriyal, curd, pickle and gulab jamun", "Vegetarian",
                BigDecimal.valueOf(350), false, true, 50);

        MealOption m2 = new MealOption(null, ac1Id, "Airbus A320neo", "Butter Chicken & Naan Platter", "NON_VEGETARIAN",
                "Tender chicken in creamy makhani gravy served with soft garlic naan and fragrant jeera rice", "Non-Vegetarian",
                BigDecimal.valueOf(450), false, true, 60);

        MealOption m3 = new MealOption(null, null, null, "Vegan Buddha Bowl", "VEGAN",
                "Organic quinoa, grilled tofu, edamame, avocado, hummus and tahini dressing", "Vegan",
                BigDecimal.valueOf(400), false, true, 30);

        MealOption m4 = new MealOption(null, null, null, "Jain Paneer Rice Delight", "JAIN",
                "Satvik paneer butter masala without onion or garlic, served with cumin rice and phulkas", "Jain",
                BigDecimal.valueOf(350), false, true, 40);

        MealOption m5 = new MealOption(null, ac2Id, "Boeing 737 MAX 8", "Grilled Herb Chicken Salad", "GLUTEN_FREE",
                "Grilled chicken breast tossed with baby spinach, arugula, walnuts, cranberries and lemon olive oil dressing", "Gluten-Free",
                BigDecimal.valueOf(420), false, true, 35);

        MealOption m6 = new MealOption(null, null, null, "Junior Wings Happy Meal", "CHILD_MEAL",
                "Mini chicken/cheese burger, crispy potato smiles, fruit pouch and chocolate cookie", "Child",
                BigDecimal.valueOf(300), false, true, 30);

        MealOption m7 = new MealOption(null, null, null, "Complimentary Beverage & Cookie Box", "COMPLIMENTARY",
                "Freshly brewed tea/coffee with butter cookies and mixed roasted nuts", "Vegetarian",
                BigDecimal.ZERO, true, true, 200);

        mealOptionRepository.saveAll(Arrays.asList(m1, m2, m3, m4, m5, m6, m7));
        logger.info("Seeded {} meal options.", mealOptionRepository.count());
    }

    // ---------------------------------------------------------------------
    // Legacy one-off flights (only when the table is completely empty)
    // ---------------------------------------------------------------------
    private void seedBaseFlights(AircraftRepository aircraftRepository, FlightRepository flightRepository) {
        if (flightRepository.count() > 0) {
            return;
        }
        logger.info("Seeding sample flights into flight_db...");
        LocalDate flightDate = LocalDate.now().plusDays(7);
        List<Aircraft> fleet = aircraftRepository.findAll();
        Aircraft defaultAc = fleet.isEmpty() ? null : fleet.get(0);

        Flight f1 = new Flight(null, "AI101", "Air India", "CHENNAI", "DELHI", flightDate,
                LocalTime.of(6, 0), flightDate, LocalTime.of(8, 45), "02:45", 180, 180, "SCHEDULED");
        Flight f2 = new Flight(null, "AI102", "Air India", "DELHI", "MUMBAI", flightDate,
                LocalTime.of(10, 30), flightDate, LocalTime.of(12, 45), "02:15", 180, 180, "SCHEDULED");
        Flight f3 = new Flight(null, "AI103", "Air India", "MUMBAI", "BANGALORE", flightDate,
                LocalTime.of(14, 0), flightDate, LocalTime.of(15, 50), "01:50", 180, 180, "SCHEDULED");
        Flight f4 = new Flight(null, "6E201", "IndiGo", "CHENNAI", "MUMBAI", flightDate,
                LocalTime.of(7, 15), flightDate, LocalTime.of(9, 15), "02:00", 180, 180, "SCHEDULED");
        Flight f5 = new Flight(null, "6E202", "IndiGo", "BANGALORE", "DELHI", flightDate,
                LocalTime.of(16, 45), flightDate, LocalTime.of(19, 30), "02:45", 180, 180, "SCHEDULED");
        Flight f6 = new Flight(null, "6E203", "IndiGo", "HYDERABAD", "CHENNAI", flightDate,
                LocalTime.of(18, 0), flightDate, LocalTime.of(19, 15), "01:15", 180, 180, "SCHEDULED");

        List<Flight> flights = Arrays.asList(f1, f2, f3, f4, f5, f6);
        if (defaultAc != null) {
            for (Flight f : flights) {
                applyAircraft(f, defaultAc);
            }
        }
        flightRepository.saveAll(flights);
        logger.info("Successfully seeded {} base flights.", flights.size());
    }

    // ---------------------------------------------------------------------
    // Recurring schedules: daily, selected weekdays and weekend-only services
    // ---------------------------------------------------------------------
    private void seedSchedules(AircraftRepository aircraftRepository,
                               WeeklyFlightScheduleRepository scheduleRepository,
                               WeeklyScheduleService weeklyScheduleService) {
        List<Aircraft> fleet = aircraftRepository.findAll();
        Aircraft a320 = pickAircraft(fleet, "VT-SKY01");
        Aircraft b737 = pickAircraft(fleet, "VT-SKY02");
        Aircraft b777 = pickAircraft(fleet, "VT-SKY03");
        Aircraft a321 = pickAircraft(fleet, "VT-SKY04");
        Aircraft a330 = pickAircraft(fleet, "VT-SKY05");
        Aircraft atr = pickAircraft(fleet, "VT-SKY06");
        Aircraft b787 = pickAircraft(fleet, "VT-SKY07");

        LocalDate start = LocalDate.now();

        record SchedSpec(String serviceNum, String src, String dst, LocalTime dep, LocalTime arr,
                         String dur, BigDecimal fare, int seats, String days, Aircraft ac) {
        }

        List<SchedSpec> specs = List.of(
                // Daily trunk routes
                new SchedSpec("SW-101", "CHENNAI", "DELHI", LocalTime.of(6, 0), LocalTime.of(8, 45), "02:45", BigDecimal.valueOf(4500), 180, ALL_DAYS, a320),
                new SchedSpec("SW-102", "DELHI", "CHENNAI", LocalTime.of(19, 30), LocalTime.of(22, 15), "02:45", BigDecimal.valueOf(4500), 180, ALL_DAYS, a320),
                new SchedSpec("SW-201", "CHENNAI", "MUMBAI", LocalTime.of(7, 15), LocalTime.of(9, 15), "02:00", BigDecimal.valueOf(3800), 180, ALL_DAYS, a320),
                new SchedSpec("SW-202", "MUMBAI", "CHENNAI", LocalTime.of(18, 30), LocalTime.of(20, 30), "02:00", BigDecimal.valueOf(3800), 180, ALL_DAYS, a320),
                new SchedSpec("SW-301", "DELHI", "MUMBAI", LocalTime.of(10, 30), LocalTime.of(12, 45), "02:15", BigDecimal.valueOf(4200), 189, ALL_DAYS, b737),
                new SchedSpec("SW-302", "MUMBAI", "DELHI", LocalTime.of(17, 0), LocalTime.of(19, 15), "02:15", BigDecimal.valueOf(4200), 189, ALL_DAYS, b737),

                // Additional genuine daily services on the flagship Delhi-Mumbai trunk route.
                // Each one is a separate scheduled instance with its own flight number, aircraft,
                // departure time and fare, so a search for DELHI-MUMBAI returns at least six
                // distinct bookable flights every day (seven on Thursday and Sunday).
                new SchedSpec("SW-311", "DELHI", "MUMBAI", LocalTime.of(5, 45), LocalTime.of(8, 0), "02:15", BigDecimal.valueOf(4350), 220, ALL_DAYS, a321),
                new SchedSpec("SW-312", "DELHI", "MUMBAI", LocalTime.of(8, 15), LocalTime.of(10, 30), "02:15", BigDecimal.valueOf(5100), 350, ALL_DAYS, b777),
                new SchedSpec("SW-313", "DELHI", "MUMBAI", LocalTime.of(13, 0), LocalTime.of(15, 15), "02:15", BigDecimal.valueOf(4650), 290, ALL_DAYS, b787),
                new SchedSpec("SW-314", "DELHI", "MUMBAI", LocalTime.of(16, 30), LocalTime.of(18, 45), "02:15", BigDecimal.valueOf(4450), 295, ALL_DAYS, a330),
                new SchedSpec("SW-315", "DELHI", "MUMBAI", LocalTime.of(20, 0), LocalTime.of(22, 15), "02:15", BigDecimal.valueOf(4250), 189, ALL_DAYS, b737),
                new SchedSpec("SW-316", "DELHI", "MUMBAI", LocalTime.of(14, 45), LocalTime.of(17, 0), "02:15", BigDecimal.valueOf(4550), 180, ALL_DAYS, a320),
                new SchedSpec("SW-321", "MUMBAI", "DELHI", LocalTime.of(6, 15), LocalTime.of(8, 30), "02:15", BigDecimal.valueOf(4400), 180, ALL_DAYS, a320),
                new SchedSpec("SW-326", "MUMBAI", "DELHI", LocalTime.of(10, 30), LocalTime.of(12, 45), "02:15", BigDecimal.valueOf(4750), 295, ALL_DAYS, a330),
                new SchedSpec("SW-322", "MUMBAI", "DELHI", LocalTime.of(9, 0), LocalTime.of(11, 15), "02:15", BigDecimal.valueOf(4700), 189, ALL_DAYS, b737),
                new SchedSpec("SW-323", "MUMBAI", "DELHI", LocalTime.of(12, 30), LocalTime.of(14, 45), "02:15", BigDecimal.valueOf(4550), 220, ALL_DAYS, a321),
                new SchedSpec("SW-324", "MUMBAI", "DELHI", LocalTime.of(19, 30), LocalTime.of(21, 45), "02:15", BigDecimal.valueOf(5250), 350, ALL_DAYS, b777),
                new SchedSpec("SW-325", "MUMBAI", "DELHI", LocalTime.of(21, 0), LocalTime.of(23, 15), "02:15", BigDecimal.valueOf(4500), 290, ALL_DAYS, b787),
                new SchedSpec("SW-401", "MUMBAI", "BANGALORE", LocalTime.of(14, 0), LocalTime.of(15, 50), "01:50", BigDecimal.valueOf(3200), 180, ALL_DAYS, a320),
                new SchedSpec("SW-402", "BANGALORE", "MUMBAI", LocalTime.of(16, 30), LocalTime.of(18, 20), "01:50", BigDecimal.valueOf(3200), 180, ALL_DAYS, a320),
                new SchedSpec("SW-501", "BANGALORE", "DELHI", LocalTime.of(16, 45), LocalTime.of(19, 30), "02:45", BigDecimal.valueOf(4800), 180, ALL_DAYS, a320),
                new SchedSpec("SW-502", "DELHI", "BANGALORE", LocalTime.of(8, 0), LocalTime.of(10, 45), "02:45", BigDecimal.valueOf(4800), 180, ALL_DAYS, a320),
                new SchedSpec("SW-601", "HYDERABAD", "CHENNAI", LocalTime.of(18, 0), LocalTime.of(19, 15), "01:15", BigDecimal.valueOf(2800), 180, ALL_DAYS, a320),
                new SchedSpec("SW-602", "CHENNAI", "HYDERABAD", LocalTime.of(9, 0), LocalTime.of(10, 15), "01:15", BigDecimal.valueOf(2800), 180, ALL_DAYS, a320),

                // Selected weekdays (Mon/Wed/Fri and Tue/Thu/Sat)
                new SchedSpec("SW-701", "DELHI", "GOA", LocalTime.of(9, 15), LocalTime.of(11, 35), "02:20", BigDecimal.valueOf(5200), 189, "MONDAY,WEDNESDAY,FRIDAY", b737),
                new SchedSpec("SW-702", "GOA", "DELHI", LocalTime.of(12, 30), LocalTime.of(14, 50), "02:20", BigDecimal.valueOf(5200), 189, "TUESDAY,THURSDAY,SATURDAY", b737),
                new SchedSpec("SW-703", "MUMBAI", "HYDERABAD", LocalTime.of(7, 30), LocalTime.of(8, 55), "01:25", BigDecimal.valueOf(3100), 180, "MONDAY,WEDNESDAY,FRIDAY,SUNDAY", a320),
                new SchedSpec("SW-704", "HYDERABAD", "MUMBAI", LocalTime.of(17, 10), LocalTime.of(18, 35), "01:25", BigDecimal.valueOf(3100), 180, "TUESDAY,THURSDAY,SATURDAY,SUNDAY", a320),
                new SchedSpec("SW-705", "BANGALORE", "CHENNAI", LocalTime.of(6, 45), LocalTime.of(7, 45), "01:00", BigDecimal.valueOf(2400), 72, "MONDAY,TUESDAY,WEDNESDAY,THURSDAY,FRIDAY", atr),
                new SchedSpec("SW-706", "CHENNAI", "BANGALORE", LocalTime.of(20, 15), LocalTime.of(21, 15), "01:00", BigDecimal.valueOf(2400), 72, "MONDAY,TUESDAY,WEDNESDAY,THURSDAY,FRIDAY", atr),
                new SchedSpec("SW-707", "DELHI", "KOCHI", LocalTime.of(11, 0), LocalTime.of(14, 10), "03:10", BigDecimal.valueOf(6100), 220, "WEDNESDAY,SATURDAY", a321),
                new SchedSpec("SW-708", "KOCHI", "DELHI", LocalTime.of(15, 0), LocalTime.of(18, 10), "03:10", BigDecimal.valueOf(6100), 220, "WEDNESDAY,SATURDAY", a321),

                // Weekend-only leisure services
                new SchedSpec("SW-801", "MUMBAI", "GOA", LocalTime.of(8, 20), LocalTime.of(9, 30), "01:10", BigDecimal.valueOf(2900), 180, "SATURDAY,SUNDAY", a320),
                new SchedSpec("SW-802", "GOA", "MUMBAI", LocalTime.of(18, 40), LocalTime.of(19, 50), "01:10", BigDecimal.valueOf(2900), 180, "SATURDAY,SUNDAY", a320),

                // Overnight services: arrival lands on the following calendar day
                new SchedSpec("SW-901", "DELHI", "MUMBAI", LocalTime.of(23, 30), LocalTime.of(1, 45), "02:15", BigDecimal.valueOf(3900), 180, "THURSDAY,SUNDAY", a320),
                new SchedSpec("SW-951", "DELHI", "BANGALORE", LocalTime.of(22, 15), LocalTime.of(0, 35), "02:20", BigDecimal.valueOf(5400), 350, ALL_DAYS, b777)
        );

        int created = 0;
        int extended = 0;
        int generated = 0;

        for (SchedSpec spec : specs) {
            List<WeeklyFlightSchedule> existing = scheduleRepository.findByServiceNumber(spec.serviceNum());
            WeeklyFlightSchedule schedule;
            if (existing.isEmpty()) {
                WeeklyScheduleRequest request = new WeeklyScheduleRequest();
                request.setServiceNumber(spec.serviceNum());
                request.setAirline("SkyWings Airlines");
                request.setSource(spec.src());
                request.setDestination(spec.dst());
                request.setDepartureTime(spec.dep());
                request.setArrivalTime(spec.arr());
                request.setDuration(spec.dur());
                request.setBaseFare(spec.fare());
                request.setTotalSeats(spec.seats());
                request.setOperatingDays(spec.days());
                request.setStartDate(start);
                request.setEndDate(SCHEDULE_END);
                request.setStatus("ACTIVE");
                request.setGenerateFlightsNow(true);
                if (spec.ac() != null) {
                    request.setAircraftId(spec.ac().getId());
                    request.setAircraftModel(spec.ac().getModel());
                    request.setRegistrationNumber(spec.ac().getRegistrationNumber());
                }
                try {
                    weeklyScheduleService.createSchedule(request);
                    created++;
                } catch (Exception ex) {
                    logger.warn("Schedule {} creation failed: {}", spec.serviceNum(), ex.getMessage());
                }
            } else {
                // Existing demonstration schedules are only extended forward; their times, fares
                // and aircraft are left exactly as an administrator last saved them.
                schedule = existing.get(0);
                boolean changed = false;
                if (schedule.getEndDate() == null || schedule.getEndDate().isBefore(SCHEDULE_END)) {
                    schedule.setEndDate(SCHEDULE_END);
                    changed = true;
                }
                if (schedule.getStartDate() != null && schedule.getStartDate().isAfter(start)) {
                    schedule.setStartDate(start);
                    changed = true;
                }
                if (changed) {
                    scheduleRepository.save(schedule);
                    extended++;
                }
                try {
                    generated += weeklyScheduleService.generateFlightsForSchedule(schedule.getId());
                } catch (Exception ex) {
                    logger.warn("Schedule {} generation failed: {}", spec.serviceNum(), ex.getMessage());
                }
            }
        }

        logger.info("Schedule seed: {} created, {} extended through {}, {} new dated instances generated.",
                created, extended, SCHEDULE_END, generated);
    }

    private Aircraft pickAircraft(List<Aircraft> fleet, String registration) {
        for (Aircraft aircraft : fleet) {
            if (registration.equalsIgnoreCase(aircraft.getRegistrationNumber())) {
                return aircraft;
            }
        }
        return fleet.isEmpty() ? null : fleet.get(0);
    }

    // ---------------------------------------------------------------------
    // Flights that operate only on one specific calendar date
    // ---------------------------------------------------------------------
    private void seedSpecificDateFlights(AircraftRepository aircraftRepository, FlightRepository flightRepository) {
        List<Aircraft> fleet = aircraftRepository.findAll();
        Aircraft a320 = pickAircraft(fleet, "VT-SKY01");
        Aircraft b777 = pickAircraft(fleet, "VT-SKY03");
        Aircraft a321 = pickAircraft(fleet, "VT-SKY04");

        record DatedFlight(String number, String src, String dst, LocalDate date,
                           LocalTime dep, LocalTime arr, String duration, int seats, Aircraft ac) {
        }

        List<DatedFlight> specials = List.of(
                new DatedFlight("SW-9901", "DELHI", "GOA", LocalDate.of(2026, 12, 24),
                        LocalTime.of(7, 45), LocalTime.of(10, 5), "02:20", 189, a321),
                new DatedFlight("SW-9902", "GOA", "DELHI", LocalDate.of(2026, 12, 25),
                        LocalTime.of(11, 15), LocalTime.of(13, 35), "02:20", 189, a321),
                new DatedFlight("SW-9903", "MUMBAI", "DELHI", LocalDate.of(2026, 12, 25),
                        LocalTime.of(15, 30), LocalTime.of(17, 45), "02:15", 180, a320),
                new DatedFlight("SW-9904", "DELHI", "MUMBAI", LocalDate.of(2026, 12, 31),
                        LocalTime.of(20, 0), LocalTime.of(22, 15), "02:15", 350, b777),
                new DatedFlight("SW-9905", "BANGALORE", "GOA", LocalDate.of(2026, 12, 31),
                        LocalTime.of(23, 45), LocalTime.of(1, 5), "01:20", 180, a320)
        );

        int created = 0;
        for (DatedFlight special : specials) {
            if (flightRepository.existsByFlightNumber(special.number())) {
                continue;
            }
            if (special.date().isBefore(LocalDate.now())) {
                continue;
            }
            LocalDate arrivalDate = special.arr().isBefore(special.dep())
                    ? special.date().plusDays(1)
                    : special.date();
            Flight flight = new Flight(null, special.number(), "SkyWings Airlines",
                    special.src(), special.dst(), special.date(), special.dep(),
                    arrivalDate, special.arr(), special.duration(), special.seats(), special.seats(), "SCHEDULED");
            applyAircraft(flight, special.ac());
            flightRepository.save(flight);
            created++;
        }
        if (created > 0) {
            logger.info("Seeded {} selected-date flight(s) through {}.", created, SCHEDULE_END);
        }
    }

    // ---------------------------------------------------------------------
    // Operational demo records: active and cancelled flights for the admin console
    // ---------------------------------------------------------------------
    private void seedOperationalFlights(AircraftRepository aircraftRepository, FlightRepository flightRepository) {
        List<Aircraft> fleet = aircraftRepository.findAll();
        Aircraft a320 = pickAircraft(fleet, "VT-SKY01");
        Aircraft b737 = pickAircraft(fleet, "VT-SKY02");
        Aircraft a330 = pickAircraft(fleet, "VT-SKY05");
        Aircraft atr = pickAircraft(fleet, "VT-SKY06");
        Aircraft b787 = pickAircraft(fleet, "VT-SKY07");

        LocalDate today = LocalDate.now();

        record OpsFlight(String number, String src, String dst, int dayOffset,
                         LocalTime dep, LocalTime arr, String duration, int seats, String status,
                         String cancelReason, Aircraft ac) {
        }

        List<OpsFlight> ops = List.of(
                new OpsFlight("SW-8801", "DELHI", "MUMBAI", 1, LocalTime.of(6, 30), LocalTime.of(8, 45), "02:15", 180, "ON_TIME", null, a320),
                new OpsFlight("SW-8802", "MUMBAI", "BANGALORE", 1, LocalTime.of(9, 45), LocalTime.of(11, 35), "01:50", 189, "DELAYED", null, b737),
                new OpsFlight("SW-8803", "BANGALORE", "DELHI", 1, LocalTime.of(14, 20), LocalTime.of(17, 5), "02:45", 295, "BOARDING", null, a330),
                new OpsFlight("SW-8804", "CHENNAI", "HYDERABAD", 2, LocalTime.of(10, 10), LocalTime.of(11, 25), "01:15", 72, "DELAYED", null, atr),
                new OpsFlight("SW-8805", "DELHI", "KOCHI", 3, LocalTime.of(7, 0), LocalTime.of(10, 10), "03:10", 290, "ON_TIME", null, b787),
                new OpsFlight("SW-8806", "DELHI", "HYDERABAD", 3, LocalTime.of(16, 40), LocalTime.of(18, 45), "02:05", 180, "CANCELLED", "Operational: unplanned aircraft maintenance at the departure gate.", a320),
                new OpsFlight("SW-8807", "HYDERABAD", "MUMBAI", 4, LocalTime.of(12, 15), LocalTime.of(13, 40), "01:25", 189, "CANCELLED", "Weather: cyclone advisory issued for the destination airport.", b737),
                new OpsFlight("SW-8808", "MUMBAI", "GOA", 5, LocalTime.of(18, 0), LocalTime.of(19, 10), "01:10", 180, "CANCELLED", "Commercial: route consolidated onto the next available service.", a320),
                new OpsFlight("SW-8809", "KOCHI", "DELHI", 6, LocalTime.of(21, 30), LocalTime.of(0, 40), "03:10", 290, "ON_TIME", null, b787)
        );

        int created = 0;
        for (OpsFlight op : ops) {
            if (flightRepository.existsByFlightNumber(op.number())) {
                continue;
            }
            LocalDate departureDate = today.plusDays(op.dayOffset());
            LocalDate arrivalDate = op.arr().isBefore(op.dep()) ? departureDate.plusDays(1) : departureDate;
            Flight flight = new Flight(null, op.number(), "SkyWings Airlines",
                    op.src(), op.dst(), departureDate, op.dep(), arrivalDate, op.arr(),
                    op.duration(), op.seats(), op.seats(), op.status());
            applyAircraft(flight, op.ac());
            if ("CANCELLED".equalsIgnoreCase(op.status())) {
                flight.setCancelledAt(LocalDateTime.now());
                flight.setCancellationReason(op.cancelReason());
            }
            flightRepository.save(flight);
            created++;
        }
        if (created > 0) {
            logger.info("Seeded {} operational demo flight(s), including cancelled services with reasons.", created);
        }
    }

    private void applyAircraft(Flight flight, Aircraft aircraft) {
        if (aircraft == null) {
            return;
        }
        flight.setAircraftId(aircraft.getId());
        flight.setAircraftModel(aircraft.getModel());
        flight.setRegistrationNumber(aircraft.getRegistrationNumber());
    }
}
