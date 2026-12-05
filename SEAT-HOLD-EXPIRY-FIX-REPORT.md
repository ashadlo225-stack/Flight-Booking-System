# SkyWings — 2-Minute Seat Hold Expiry & Aircraft Seat Map

Date: 2026-10-13 · Scope: seat-service, booking-service (one field), Angular seat-selection page

## 1. Root cause of the indefinite holds

`SeatServiceImpl.holdSeat()` only flipped `seats.status` to `HELD` and published a `SeatHeldEvent`:

```java
seat.setStatus("HELD");
Seat saved = seatRepository.save(seat);
```

The `seats` table had **no hold timestamp at all** (`Seat` had only `id, flightId, seatNumber,
seatClass, status, bookingId, createdAt, updatedAt`), there was no scheduled cleanup, and every
read path (`getSeatsByFlightId`, `getAvailableSeatsByFlightId`) filtered on `status`, so a `HELD`
row stayed unavailable for ever unless a booking confirmed it or somebody called
`/release`. The Angular timer was a pure client-side `setInterval(120)` that was restarted from
`120` on every hold, so it neither survived a refresh nor influenced the server.

Evidence found in the running database (`GET /api/seats/flight/1`): seats `1E, 1F, 3E, 4D, 5E`
were `HELD` with `heldBy = null` and no expiry — leftovers of the old implementation.

## 2. Backend changes (seat-service)

| File | Change |
| --- | --- |
| [Seat.java](seat-service/src/main/java/com/flight/seat/entity/Seat.java) | Persistent `held_by`, `held_at`, `expires_at` columns plus `hasActiveHold(now)`, `hasExpiredHold(now)`, `clearHold()` |
| [SeatRepository.java](seat-service/src/main/java/com/flight/seat/repository/SeatRepository.java) | `findWithLockById` (`SELECT … FOR UPDATE`), `findExpiredHolds`, `findActiveHoldsByUser` |
| [SeatServiceImpl.java](seat-service/src/main/java/com/flight/seat/service/SeatServiceImpl.java) | Server-enforced 2-minute holds, lazy expiry on every read/write, takeover of expired holds, hold ownership checks, `getActiveHolds`, `getHoldStatus`, `releaseExpiredHolds` |
| [SeatResponse.java](seat-service/src/main/java/com/flight/seat/dto/SeatResponse.java) | `heldBy`, `heldAt`, `expiresAt`, `holdSecondsRemaining`, `serverTime`, `holdActive` |
| [SeatHoldRequest.java](seat-service/src/main/java/com/flight/seat/dto/SeatHoldRequest.java) | Documents that `holdDurationMinutes` from the client is ignored |
| [SeatBookRequest.java](seat-service/src/main/java/com/flight/seat/dto/SeatBookRequest.java) | Optional `userId` so a booking cannot steal somebody else's live hold |
| [SeatController.java](seat-service/src/main/java/com/flight/seat/controller/SeatController.java) | `GET /api/seats/holds?userId=`, `GET /api/seats/{id}/hold-status`, `POST /api/seats/holds/release-expired` |
| [SeatHoldConfig.java](seat-service/src/main/java/com/flight/seat/config/SeatHoldConfig.java) | Server `Clock` bean + `@EnableScheduling` |
| [SeatHoldCleanupScheduler.java](seat-service/src/main/java/com/flight/seat/config/SeatHoldCleanupScheduler.java) | Releases expired holds every 15 s (configurable) |
| [application.properties](seat-service/src/main/resources/application.properties) | `seat.hold.duration-minutes=2`, `seat.hold.cleanup-interval-ms=15000` |
| [BookingServiceImpl.java](booking-service/src/main/java/com/flight/booking/service/BookingServiceImpl.java) + [SeatBookRequestDto.java](booking-service/src/main/java/com/flight/booking/dto/SeatBookRequestDto.java) | Seat confirmation now carries the booking's `userId` |

### Hold rules implemented (server time only)

* A hold is exactly `now + 2 minutes` (`@Value("${seat.hold.duration-minutes:2}")`, never taken
  from the request body). The response returns `holdSecondsRemaining` and `serverTime` so clients
  never have to trust their own clock.
* `holdSeat` takes a **row lock** for the whole transaction, so two passengers racing for one seat
  are serialized: one gets `200`, the other `409`.
* `holdSeat` on a seat this same passenger already holds returns the **existing** expiry untouched
  — a refresh (or a duplicate click) can never buy another two minutes.
* `holdSeat` on an **expired** hold releases it and grants a fresh hold, so an overdue hold never
  blocks the next passenger, even before the cleanup task runs.
* A `HELD` row with **no** expiry timestamp (leftover of the old code) is treated as an expired
  hold and reclaimed everywhere.
* Reads (`getSeatsByFlightId`, `getAvailableSeatsByFlightId`, `getAllSeats`, `getActiveHolds`,
  `getHoldStatus`) release overdue holds before answering, so availability is always truthful.
* `bookSeat` clears the hold fields, so hold cleanup can never release a confirmed seat; it also
  refuses a seat that is held by a *different* passenger.
* `releaseSeat`, `releaseSeatByBookingId`, `markSeatCheckedIn` and class/status updates all clear
  the hold fields.
* Expired holds belong to nobody: `GET /api/seats/{id}/hold-status` reports
  `holdActive=false`/`holdSecondsRemaining=null` and `GET /api/seats/holds` stops listing them.

### Deliberate trade-off (requirement "an expired hold cannot be used to complete checkout")

Seat confirmation (`bookSeat`) is intentionally **permissive about a seat whose own hold lapsed but
which nobody else has taken**: rejecting it would leave a *paid* booking with a seat that is never
marked `BOOKED` (the seat sync from booking-service is best-effort), i.e. a double-bookable seat —
which requirement 5 forbids. Enforcement of "an expired hold cannot complete checkout" therefore
sits at the hold boundary, where it is actually meaningful:

* the server stops reporting the hold (`/holds`, `/hold-status`, `holdActive=false`), and
* the seat page asks the server for the live holds immediately before checkout and **blocks
  navigation** when any of them is gone (button disabled, red notice, allocations cleared), and
* the seat itself is genuinely released, so another passenger can take it — the first passenger's
  booking then fails at confirmation if the seat is gone.

## 3. Frontend changes (Angular)

| File | Change |
| --- | --- |
| [seat-selection.component.ts](frontend/src/app/features/booking/seat-selection/seat-selection.component.ts) | Server-driven hold tracking (`deadlineMs` from `holdSecondsRemaining`, clock-skew offset from `serverTime`), restore-on-load, per-seat expiry, deselect/switch release, hand-back when the passenger leaves the booking flow, checkout guard, cabin data (sections, exit rows, legroom, position, cabin price) |
| [seat-selection.component.html](frontend/src/app/features/booking/seat-selection/seat-selection.component.html) | Realistic cabin: cockpit nose with windows, port/starboard axis labels, galley+lavatory dividers, per-section headers with row ranges, 3+3 rows with the aisle carrying the row number, exit-row highlight/badge/footnote, tail section, full legend, accessible seat buttons |
| [seat-selection.component.css](frontend/src/app/features/booking/seat-selection/seat-selection.component.css) | Fuselage shell, nose, tail, aisle, responsive seat sizes, focus-visible ring |
| [seat.models.ts](frontend/src/app/core/models/seat.models.ts) | Hold metadata on `Seat`, `CHECKED_IN` status |
| [seat.service.ts](frontend/src/app/core/services/seat.service.ts) | `getActiveHolds(userId)`, `getHoldStatus(seatId)` |

Behaviour:

* Countdown starts from the **server's** remaining seconds (02:00 on a fresh hold, less on a page
  refresh) and only interpolates locally between server answers; when it reaches zero the client
  re-asks the server before dropping anything, then releases the seat, clears that passenger's
  allocation and shows *"Your seat hold has expired. Please select your seats again."*
* On load (refresh, back navigation, leg switch) `GET /api/seats/holds?userId=` restores live holds
  onto the unseated passengers of the current leg — the timer continues, it is never restarted.
* Clicking a held seat of your own releases it; picking a different seat releases the previous one
  immediately; navigating out of `/booking/**` (for example back to the flight dashboard) hands
  every live hold back straight away, while moving on to passenger details or checkout keeps them.
  Multiple passengers and multiple legs each keep their own hold and deadline.
* Cabin layout is derived from the backend inventory: columns are split A B C | aisle | D E F (2|2
  for four-column cabins) with any extra column letter still shown; section boundaries, row numbers
  and cabin class come from the seat rows; exit rows are derived from the economy layout and drive
  the legroom indicator; seat prices reuse the existing class multipliers.
* Seat buttons expose `aria-label` (seat, cabin, window/aisle/middle, legroom, exit row, state),
  `aria-pressed`, `disabled`, hover/selected/disabled states and a focus ring.

## 4. Tests

New/updated tests:

* [SeatServiceImplTest.java](seat-service/src/test/java/com/flight/seat/service/SeatServiceImplTest.java) — 28 tests: hold expires after exactly 2 minutes (fixed `Clock`), re-hold does not restart the timer, live hold by another passenger is rejected, expired hold is taken over, expired hold reported `AVAILABLE`, available-seat query includes expired holds, `getActiveHolds` reports only live holds, `hold-status` reports an expired hold as inactive, cleanup releases only overdue holds, a legacy `HELD` row without expiry is reclaimed, booking clears the hold fields and cannot steal a live hold, plus a two-thread concurrency test (exactly one winner).
* [SeatHoldExpiryTest.java](seat-service/src/test/java/com/flight/seat/entity/SeatHoldExpiryTest.java) — 6 tests: only `HELD` seats may be released by cleanup, so a `BOOKED`/`CHECKED_IN` seat with a stale timestamp is never touched.
* [seat-selection.component.spec.ts](frontend/src/app/features/booking/seat-selection/seat-selection.component.spec.ts) — 8 tests: countdown starts from the server value, a partially used hold is not extended, the interval ticks and is cleared on destroy (no leaked periodic timer), checkout is blocked when the server no longer recognises the hold, checkout proceeds while it is live, holds are released when the passenger leaves the booking flow and kept when they move on to the next booking step.
* [landing.component.spec.ts](frontend/src/app/features/landing/landing.component.spec.ts) — added the missing `provideHttpClient()` so the pre-existing spec can run at all.
* New Angular test target: [angular.json](frontend/angular.json) `test` → karma, [karma.conf.js](frontend/karma.conf.js) (headless Chrome, auto-detects a local Chrome/Edge, honouring `CHROME_BIN`), [tsconfig.spec.json](frontend/tsconfig.spec.json), dev-dependencies `karma`, `jasmine-core`, `karma-jasmine`, `karma-chrome-launcher`, `karma-jasmine-html-reporter`, `karma-coverage`, `@types/jasmine`.

Results: `mvn -pl seat-service,booking-service test` → seat-service **34/34**, booking-service
**28/28**; `mvn -pl payment-service test` → **22/22**; `npx ng test --watch=false` → **23/23**
(exit 0); `npm run build` → exit 0 (only the pre-existing `admin-dashboard.component.css` budget
warning).

## 5. Live verification (running stack, gateway :8080)

Fast checks (passenger A = customer id 13, passenger B = admin id 12):

* `POST /api/seats/5/hold` → `200`, `status=HELD`, `expiresAt = serverTime + 2min`, `holdSecondsRemaining = 120`.
* `GET /api/seats/holds?userId=13` → the seat with 119 s.
* Re-holding the same seat 3 s later → `200`, **`holdSecondsRemaining = 116`** and the same expiry (only MySQL's microsecond truncation differs) → the timer was not restarted.
* Passenger B holds A's seat → `409 Seat 2A is currently held by another passenger`.
* Two simultaneous holds of one fresh seat → **1 × 200 and 1 × 409**.
* `POST /release` → `AVAILABLE`, `heldBy/expiresAt = null`.

Expiry, with no requests in between (so only the scheduled task could act): hold created 15:47:14
(`expiresAt 15:49:14`); at 15:49:17 the scheduler logged `Cleanup released 1 expired seat hold(s)`;
afterwards the seat was `AVAILABLE`, `holdActive=false`, absent from `/holds`, and passenger B could
hold it with a fresh 120 s. The relaunched seat-service reclaimed the five stuck legacy holds on
flight 1 (`Releasing HELD hold on seat … expired`) and others on flights 2/9/199 in the same pass.

Booking + payment regression (through the gateway): two seats held → `POST /api/bookings` → `201`
PENDING `BK-7810F4EA` (total ₹9 450) → `POST /api/payments` → `201 SUCCESS` → booking `CONFIRMED`
with tickets `TKT-7810F4EA-01/02`, and both seats became `BOOKED` with `bookingId=48` and all hold
fields cleared. `POST /api/seats/holds/release-expired` then reported `{releasedHolds: 0}` and the
seats stayed `BOOKED`.

Browser (Chrome/Chromium against the live dev server):

* Cabin renders as a real aircraft: flight-deck nose with windows, port/starboard labels, galley +
  lavatory dividers, `BUSINESS (rows 1–1) / PREMIUM ECONOMY (2–3) / ECONOMY (4–5)` sections with the
  aisle carrying the row number, exit row 4 highlighted with `EXIT` and the legroom footnote, rear
  cabin/tail. Seat 3+3 split verified as `A B C | aisle | D E F` (an extra `99Z` seat in the test
  data stays visible on the right).
* Holding a seat shows "1 seat reserved for you… 01:49 left", the passenger card and panel
  countdowns, and the seat label switches to "selected for passenger 1"; the countdown measured
  `00:37 → 00:34` over 3 s.
* **Refresh:** after a reload the hold came back on the same seat/passenger with `00:54` remaining
  (continuing, not restarted at 02:00).
* Clicking the selected seat again released it: label back to `available`, `aria-pressed=false`,
  banner gone, server holds empty and the seat `AVAILABLE`.
* **Expiry with the page open:** hold placed 16:03:35 (`until 16:05:35.712`); at 16:05:35.787 the
  server logged the release from the app's own request; the page showed
  *"⌛ Your seat hold has expired. Please select your seats again. (Seat 3A)"*, no selected seats,
  the seat back to `available`, and **checkout disabled** ("Select All Seats (Leg 1 of 1)").
* Multi-passenger: `?adults=2` → 4A for passenger 1 and 4B for passenger 2 with two independent
  server deadlines (65 s / 87 s), one banner showing the earliest.
* Multi-leg (round trip): `L1: 5A` and `L2: 1C` for the same passenger, two holds on two flights,
  and the checkout button enabled only while both are live.
* **Leaving the flow:** a live hold on seat 5A/ flight 7 (`81 s` remaining) was released the moment
  "← Back to Flights" was clicked — `GET /api/seats/holds?userId=12` empty right after, seat
  `AVAILABLE` with `heldBy/expiresAt = null`, ~75 s before the two minutes would have elapsed.

## 6. Limitations / not run

* **No server-side veto of a lapsed hold at confirmation time** — see the trade-off in §2. The
  seat page blocks checkout, but a client that bypasses the UI can still have booking-service book
  a seat that is genuinely free (and will fail if another passenger took it).
* The seat page restores holds onto unseated passengers in the order the server returns them, so
  if a passenger with several holds refreshes, the *seat-per-passenger mapping* can differ from the
  original click order (all holds are still attributed to the right passenger set).
* The round-trip/multi-leg checks were run with one flight per leg; a 3+ leg trip was not exercised
  in the browser.
* Holds are stored on the seat row, so a seat's history of holds is not kept (only the current one).
* Angular tests run in headless Chrome; `CHROME_BIN` can override the auto-detected browser.
* `payment/invoice/notification/checkin/profile/tracking` services were not restarted (untouched),
  and no full end-to-end e2e suite exists in the repo.

## 7. Test data left behind

* Booking `BK-7810F4EA` (id 48, CONFIRMED, PAID) with seats `2A`/`2B` on flight 1 — created by the
  booking/payment regression run above and intentionally left in place.
* The user's own browser session created booking `BK-91CBEC4E` (boarding pass) while the shared
  preview was open; that was a human action, not part of the automated verification.
* All holds created during verification were released, so no seat is left `HELD`.

No commits were made.
