-- =============================================================================
-- 11_backfill_missing_fares.sql
-- BASE-PRICE / FARE BACKFILL MIGRATION  (safe to re-run, insert-only)
-- =============================================================================
-- Why this exists
-- ---------------
-- Flights live in `flight_db.flights` and their prices live in
-- `flight_fare_db.fares` (owned by fare-service). Flight rows created by the
-- weekly-schedule generator (`POST /api/flights/schedules/{id}/generate`) and by
-- the admin flight form never had a matching fare row, so:
--   * fare-service returned HTTP 404 for those flights, and
--   * the Admin Console's "Base price" column fell back to a client-side ₹0.
--
-- This migration inserts one ECONOMY fare row for every flight that does not
-- have any fare row yet. It never updates or deletes existing rows, so valid
-- prices are preserved and the script can be run any number of times.
--
-- Price source, in order of preference:
--   1. `flight_db.weekly_flight_schedules.base_fare` for the schedule the flight
--      was generated from (flight number is "<service_number>-<yymmdd>"). This is
--      the price an administrator configured, so it is the authoritative one.
--   2. The route table below, for hand-created flights that have no schedule.
--   3. 4000.00 as a documented last-resort default.
--
-- Tax/discount convention for backfilled rows (documented, deterministic):
--   tax      = 10% of base fare (half-up to 2 decimals)
--   discount =  5% of base fare (half-up to 2 decimals)
--   final    = base + tax - discount
--
-- NOTE: sql/00..10 are legacy bootstrap scripts for an older schema and contain
-- DROP TABLE statements. Do not run them against an existing development
-- database. This file is standalone, additive and re-runnable.
--
-- Usage:
--   mysql --defaults-extra-file=<credentials.cnf> < sql/11_backfill_missing_fares.sql
-- =============================================================================

-- Report what is about to change (informational).
SELECT COUNT(*) AS flights_without_fare_before
FROM flight_db.flights f
WHERE NOT EXISTS (SELECT 1 FROM flight_fare_db.fares fa WHERE fa.flight_id = f.id);

INSERT INTO flight_fare_db.fares
    (flight_id, class_type, base_fare, tax, discount, final_fare, currency, created_at, updated_at)
SELECT
    f.id,
    'ECONOMY',
    pricing.base_fare,
    ROUND(pricing.base_fare * 0.10, 2),
    ROUND(pricing.base_fare * 0.05, 2),
    ROUND(pricing.base_fare + ROUND(pricing.base_fare * 0.10, 2) - ROUND(pricing.base_fare * 0.05, 2), 2),
    'INR',
    NOW(6),
    NOW(6)
FROM flight_db.flights f
JOIN (
    SELECT
        f2.id,
        COALESCE(
            (SELECT s.base_fare
               FROM flight_db.weekly_flight_schedules s
              WHERE f2.flight_number LIKE CONCAT(s.service_number, '-%')
                AND s.base_fare IS NOT NULL
                AND s.base_fare > 0
              ORDER BY CHAR_LENGTH(s.service_number) DESC
              LIMIT 1),
            (CASE
                WHEN (f2.source = 'DEL'     AND f2.destination = 'BOM')      THEN 4500.00
                WHEN (f2.source = 'BOM'     AND f2.destination = 'DEL')      THEN 4500.00
                WHEN (f2.source = 'DELHI'   AND f2.destination = 'MUMBAI')   THEN 5200.00
                WHEN (f2.source = 'MUMBAI'  AND f2.destination = 'DELHI')    THEN 5200.00
                WHEN (f2.source = 'CHENNAI' AND f2.destination = 'DELHI')    THEN 4500.00
                WHEN (f2.source = 'DELHI'   AND f2.destination = 'CHENNAI')  THEN 4500.00
                WHEN (f2.source = 'CHENNAI' AND f2.destination = 'MUMBAI')   THEN 3800.00
                WHEN (f2.source = 'MUMBAI'  AND f2.destination = 'CHENNAI')  THEN 3800.00
                WHEN (f2.source = 'DELHI'   AND f2.destination = 'BANGALORE') THEN 4800.00
                WHEN (f2.source = 'BANGALORE' AND f2.destination = 'DELHI')  THEN 4800.00
                WHEN (f2.source = 'HYDERABAD' AND f2.destination = 'CHENNAI') THEN 2800.00
                WHEN (f2.source = 'CHENNAI' AND f2.destination = 'HYDERABAD') THEN 2800.00
                ELSE 4000.00
            END)
        ) AS base_fare
    FROM flight_db.flights f2
    WHERE NOT EXISTS (SELECT 1 FROM flight_fare_db.fares fa2 WHERE fa2.flight_id = f2.id)
) AS pricing ON pricing.id = f.id;

-- Verification: every flight must now have at least one fare row.
SELECT COUNT(*) AS flights_without_fare_after
FROM flight_db.flights f
WHERE NOT EXISTS (SELECT 1 FROM flight_fare_db.fares fa WHERE fa.flight_id = f.id);

SELECT COUNT(*) AS total_fares_after FROM flight_fare_db.fares;
