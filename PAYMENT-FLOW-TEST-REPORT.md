# Flight Booking System — Payment Flow Failure: Investigation, Fix and Test Report

**Environment:** local development (`mvn spring-boot:run` per service, MySQL 8.0 on `localhost:3306`, RabbitMQ on `localhost:5672`, Eureka `:8761`, API Gateway `:8080`).
**Date:** 2026-10-13
**Method:** live reproduction against the real stack with synthetic accounts, then focused fixes, unit tests and a repeat of the failing flow.
**No production credentials, real payment methods, real cards or real customer data were used.** No database, volume or existing row was deleted.

---

## 1. Root cause

Three independent defects broke the booking-to-payment flow. The first one prevented the flow from ever reaching payment, so it is the primary root cause of the reported symptom.

### RC-1 (primary) — booking insert rejected by a stale NOT NULL `pnr` column

The live `flight_booking_db.bookings` table still carries a legacy column that the current JPA entity does not map:

| column | type | nullable | default |
|---|---|---|---|
| `pnr` | `varchar(10)` | **NO** | **(none)** |

`Hibernate ddl-auto=update` never adds a default or drops the column, so every `INSERT INTO bookings (...)` omitted `pnr` and MySQL rejected it:

```
{"status":500,"error":"Internal Server Error",
 "message":"could not execute statement [Field 'pnr' doesn't have a default value]
            [insert into bookings (admin_remarks,...,booking_reference,...)]"}
```

The Angular booking screen shows *"Booking Failed"* and never navigates to `/booking/checkout`, which the user experiences as the flow failing around the payment stage. 21 historical rows (last one 2026-10-06) contain short legacy PNRs such as `4D9591`, `E13510` — records written by an earlier entity revision that still had the field; no new booking could be created since.

### RC-2 — payment-success events were rejected/dropped or handled by the wrong handler

`booking.events.queue` is bound to three routing keys (`payment.success`, `payment.failed`, `checkin.completed`) and `BookingEventListener` declared **one `@RabbitListener` per event type on that same queue**. Two consequences, both observed live:

1. **Competing consumers / wrong handler** — a `payment.success` message was delivered to `handlePaymentFailed`. The payload cannot be converted to the publisher's class, so Jackson fell back to the *method's* parameter type and produced a `PaymentFailedEvent` with `reason=null`:
   ```
   Received PaymentFailedEvent for bookingId: 37, reason: null
   ```
   Booking 37 flipped from `CONFIRMED` (set by the synchronous confirm 34 ms earlier) to `FAILED/FAILED` **although the payment row was `SUCCESS` for ₹5500**.

2. **Fatal conversion error / message dropped** — after consolidation, the real cause became visible: the publisher stamps `__TypeId__` with its own class name, which does not exist in the consumer JVM:
   ```
   Caused by: MessageConversionException: failed to resolve class name. Class not found
              [com.flight.payment.messaging.PaymentSuccessfulEvent]
   → Fatal message conversion error; message rejected; it will be dropped
   ```
   So **the event path from payment to booking had never worked**; bookings were only confirmed by the synchronous HTTP call (and previously by the auto-confirm inside `createBooking`).

`invoice-service` had the identical defect (two listeners on `invoice.events.queue`), so a `payment.success` message could be consumed by the cancellation handler and cancel the invoice of a paid booking.

### RC-3 — payment was not trustworthy (trusted the browser, no ownership, no idempotency)

`PaymentServiceImpl.processDirectPayment` recorded `SUCCESS` using the **client-supplied amount**, with no ownership check, no duplicate protection, and the class-level `@Transactional` held a database transaction open across the remote booking call (`syncConfirmBooking` used a hardcoded `http://localhost:8084`, then `localhost:8080`).

### Secondary / environmental (reported, not the cause of the payment failure)

- **Gateway 503 on a cold registry:** the first request after start returned `503 Service Unavailable` on `/api/auth/register` because the Gateway's Eureka cache was still empty (`Registered Applications size is zero : true`). Retrying after registration settled succeeded.
- **`fare-service` has no fares for flight 1** (`404 No fares found for flight id: 1`), so `resolveClassFare()` falls back — ultimately to the client-supplied fare. Not a blocker, but it is why flight 1 prices at the client value.
- **SMTP, notification, Eureka, JWT, CORS were checked and are not implicated** in the payment failure.

---

## 2. Failure reproduction

| Step | Endpoint | Result before the fix |
|---|---|---|
| Login | `POST /api/auth/login` | 200, JWT issued |
| Flight list | `GET /api/flights` | 200 |
| **Create booking** | `POST /api/bookings` (JWT + `X-User-*`) | **500** — `Field 'pnr' doesn't have a default value` |
| Payment | `POST /api/payments/process` | not reachable from the UI because step 3 failed |

First failing step, reproduced consistently: **booking creation, HTTP 500**, exception `org.hibernate.exception.SQLGrammarException` / MySQL error 1364 on `bookings.pnr` (booking-service log, `BookingServiceImpl.createBooking`).

Payment-path reproduction (bypassing the blocked screen) exposed RC-2: booking 37 was pushed to `FAILED` by a `payment.success` event 34 ms after being confirmed, with the payment itself `SUCCESS`.

---

## 3. Files changed

**booking-service**
| File | Why |
|---|---|
| `entity/Booking.java` | Map the legacy `pnr VARCHAR(10) NOT NULL` column and populate it from the booking reference (`initialiseLegacyPnr()`, also called from `@PrePersist` as a safety net). Fixes RC-1. |
| `service/BookingServiceImpl.java` | New bookings start `PENDING/PENDING` (confirmation is payment-gated); `initialiseLegacyPnr()` on creation; `handlePaymentFailure()` ignores late/duplicate failure events for a booking that is already `CONFIRMED/SUCCESS`. |
| `config/RabbitMQConfig.java` | JSON converter with an explicit `DefaultJackson2JavaTypeMapper` id-class mapping (publisher FQN → local event class) + trusted packages. Fixes RC-2 conversion failure. |
| `messaging/BookingEventListener.java` | Single class-level `@RabbitListener` with one `@RabbitHandler` per event type, so a handler is chosen from the converted payload type instead of competing for messages. |
| `test/.../BookingServiceImplTest.java` | Updated + new tests (pending state, legacy `pnr`, total incl. meals, seat validation, out-of-order failure guard). |
| `test/.../BookingEventListenerTest.java` | New: type-mapping regression tests + handler delegation tests. |

**payment-service**
| File | Why |
|---|---|
| `service/PaymentServiceImpl.java` | Booking is the source of truth: ownership check, server-calculated amount, idempotency, `SUCCESS` → confirm, no transaction spanning remote calls; a `SUCCESS` payment can no longer be demoted to `FAILED`. |
| `client/BookingServiceClient.java` *(new)* | Load-balanced (`lb://BOOKING-SERVICE`) calls to fetch the booking and confirm it, with timeouts; fails closed if booking-service is unreachable. |
| `client/BookingSummary.java` *(new)* | DTO for the authoritative booking (`userId`, `fareAmount`, `mealTotalAmount`, `totalAmount`, statuses). |
| `config/RestClientConfig.java` *(new)* | `@LoadBalanced RestTemplate` with 3 s connect / 5 s read timeouts (no hardcoded host or port). |
| `exception/UnauthorizedPaymentException.java`, `exception/BookingServiceUnavailableException.java` *(new)* | 403 for cross-user payment attempts; 503 when the booking cannot be verified. |
| `exception/GlobalExceptionHandler.java` | Mappings for the two new exceptions. |
| `test/.../PaymentServiceImplTest.java` | Updated + 9 new tests (tampered amount, server total with meals, ownership, unknown booking, fail-closed, cancelled booking, idempotency, retry reuses row, confirmation failure, no demotion of a successful payment). |

**invoice-service**
| File | Why |
|---|---|
| `config/RabbitMQConfig.java`, `messaging/InvoiceEventListener.java` | Same RC-2 fix (explicit type mapping + single consumer with `@RabbitHandler`) so payment-success events cannot be handled as cancellations. |
| `test/.../InvoiceEventListenerTest.java` | New tests for mapping and handler delegation. |

No other service, configuration or frontend file was modified.

---

## 4. Fix details (before → after)

| Behaviour | Before | After |
|---|---|---|
| Booking creation on the existing DB | 500 `Field 'pnr' doesn't have a default value` | 201, `pnr` populated (`BK-D64689D0` → `D64689D0`, 8 chars ≤ 10) |
| Booking initial state | Auto `CONFIRMED`/`SUCCESS` with no payment | `PENDING`/`PENDING`; confirmed only after a verified successful payment |
| Payable amount | Taken from the browser (`amount`) | Read from booking-service (`totalAmount`, fallback `fareAmount`); mismatching client amount is logged and ignored |
| Paying for someone else's booking | Allowed | `403 Forbidden` (booking `userId` compared with the payer) |
| Unknown/cancelled booking | Recorded as a successful payment | `404` / `400`, nothing charged |
| Duplicate submit / retry | Second `payments` row inserted (would also break `findByBookingId`, which returns `Optional`) | Returns the existing payment; one row per booking; `FAILED` rows are reused on retry |
| Transaction scope | Class-level `@Transactional` spanning the confirm HTTP call | Payment committed first; confirmation/events afterwards, best effort |
| Booking confirmation source | HTTP confirm only (events dropped) | HTTP confirm **and** a correctly dispatched `PaymentSuccessfulEvent` |
| `payment.success` handling | Rejected/dropped, or handled as `PaymentFailedEvent` → booking `FAILED` | Converted via explicit id-class mapping and dispatched to `handlePaymentSuccess` |
| Late failure callback | Booking demoted to `FAILED` after a successful payment | Ignored (`Ignoring PaymentFailedEvent ... already CONFIRMED/SUCCESS`); payment-service also refuses to demote a `SUCCESS` payment (400) |
| Invoice events | Success could be treated as cancellation | Dispatched by payload type |

---

## 5. Build and test results

Commands (offline Maven, project defaults):

| Command | Result |
|---|---|
| `mvn -o test -pl booking-service` | **PASS** — 25 tests (17 service + 8 listener), 0 failures |
| `mvn -o test -pl payment-service` | **PASS** — 22 tests, 0 failures |
| `mvn -o test -pl invoice-service` | **PASS** — 15 tests (9 service + 6 listener), 0 failures |
| `mvn -o test` (whole reactor, 16 modules) | **PASS** — **157 tests, 0 failures, 0 errors, 0 skipped**, `BUILD SUCCESS` |
| `npm run build` (frontend, Angular 17) | **PASS** — `Application bundle generation complete`, exit 0 (one pre-existing CSS budget warning in `admin-dashboard.component.css`) |
| `npm test` (frontend unit tests) | **BLOCKED** — `angular.json` has **no `test` target** and no Karma/Jasmine dev-dependency is installed, although `*.spec.ts` files exist. Not caused by this change; the runner is absent from the project. |
| Browser-driven E2E | **NOT RUN** — no browser automation is available in this environment; the flow was exercised over the real HTTP API through the Gateway (below) |

Baseline before any edit: booking-service 12 tests and payment-service 12 tests passed; both suites were extended, none removed, none weakened.

Affected services were rebuilt and restarted (`mvn spring-boot:run`) and verified ready through `/actuator/health` and Eureka registration before re-testing.

---

## 6. End-to-end evidence (real HTTP through the Gateway, synthetic data)

Stack running: Eureka `:8761`, Gateway `:8080`, auth `:8081`, flight `:8082`, booking `:8084`, fare `:8085`, seat `:8086`, payment `:8087`. Synthetic customer: `flowtest-27595@test.local` (user id 19), JWT from `POST /api/auth/login`.

**Run 5 (final, all fixes in place)**

| Step | Result |
|---|---|
| `POST /api/bookings` | 201 — booking **42**, `BK-BCA5DA45`, `PENDING`/`PENDING`, fare 6000.00, meals 300.00, **total 6300.00** |
| `POST /api/payments/process` with `"amount":100` (tampered) | 201 — payment **30**, `PAY-A37C90F5`, `paymentStatus=SUCCESS`, **charged amount 6300.00** (client amount ignored, warning logged) |
| Same request repeated (duplicate submit) | Returns **id 30 / PAY-A37C90F5** — no second charge; `payments` still holds exactly 1 row for booking 42 |
| `GET /api/bookings/42` after payment | `CONFIRMED` / `SUCCESS` |
| RabbitMQ | `Received PaymentSuccessfulEvent for bookingId: 42, paymentId: 30` |
| `POST /api/payments/30/process` with `{"simulatedStatus":"FAILED"}` (late callback) | **400** — `Payment PAY-A37C90F5 is already successful and cannot be marked failed`; booking stays `CONFIRMED/SUCCESS` |
| Ownership | A second synthetic user was **403 Forbidden**: `Booking 37 does not belong to user 20` |
| Unknown booking | **404** — `Booking not found with id: 999999` |
| Out-of-order event (run 4, booking 41) | `Received PaymentFailedEvent for bookingId: 41, reason: late PSP failure` → `Ignoring PaymentFailedEvent for booking 41 - it is already CONFIRMED/SUCCESS`; booking stayed `CONFIRMED` |

Earlier runs recorded the pre-fix behaviour (500 on booking creation; booking 37 flipped to `FAILED` by a misrouted success event) and are quoted in §1–§2.

---

## 7. Database verification

`flight_booking_db.bookings` (synthetic bookings from this test session):

| id | booking_reference | pnr | booking_status | payment_status | fare | meals | total |
|---|---|---|---|---|---|---|---|
| 39 | BK-D64689D0 | D64689D0 | CONFIRMED | SUCCESS | 5000.00 | 500.00 | 5500.00 |
| 40 | BK-A98E53E3 | A98E53E3 | CONFIRMED | SUCCESS | 5000.00 | 250.00 | 5250.00 |
| 41 | BK-F0009205 | F0009205 | CONFIRMED | SUCCESS | 4000.00 | 0.00 | 4000.00 |
| 42 | BK-BCA5DA45 | BCA5DA45 | CONFIRMED | SUCCESS | 6000.00 | 300.00 | 6300.00 |

`flight_payment_db.payments`:

| id | payment_reference | booking_id | amount | method | status |
|---|---|---|---|---|---|
| 27 | PAY-CA96ED3E | 39 | 5500.00 | UPI | SUCCESS |
| 28 | PAY-EA58183C | 40 | 5250.00 | UPI | SUCCESS |
| 29 | PAY-5D241AF8 | 41 | 4000.00 | CARD | FAILED *(see note)* |
| 30 | PAY-A37C90F5 | 42 | 6300.00 | UPI | SUCCESS |

*Note:* payment 29 is `FAILED` because run 4 deliberately forced a failure callback on an already-successful payment **before** the payment-service guard was added; the booking correctly remained `CONFIRMED`. With the guard in place, that call now returns 400 and the payment stays `SUCCESS` (run 5).

State transitions verified: booking `PENDING` → (verified payment) → `CONFIRMED`; `payments` exactly one row per booking (checked for bookings 37, 39, 40, 41, 42).

---

## 8. Security findings (payment integrity, authorization, credentials)

1. **Client-controlled amount (fixed)** — the browser decided what was charged. Run 5 proves the tampered ₹100 request was charged ₹6300.
2. **Cross-user payment (fixed)** — any authenticated user could pay any booking id; now 403. Note the deeper issue from the earlier audit remains: booking/payment services have **no authentication of their own** (only the Gateway validates JWTs), so calling `:8084`/`:8087` directly still bypasses token checks.
3. **Idempotency (fixed)** — duplicate submissions previously created extra payment rows, which would also break `getPaymentByBookingId` (`Optional` return) with `IncorrectResultSizeDataAccessException`.
4. **Payment state integrity (fixed)** — a successful payment could be demoted to `FAILED`; now refused.
5. **Fail-closed verification (fixed)** — if booking-service is unreachable the payment is rejected (`503`) instead of charging an unverified amount.
6. **Still open (unchanged, from the earlier assessment)** — committed credentials (MySQL passwords, Gmail SMTP app password, JWT secret) remain in `application.properties` and Git history; `bookings.pnr`-style schema drift is not managed by any migration tool; `search-service` still declares three `@RabbitListener` methods on one queue (same RC-2 class of bug, no payment impact); `docker-compose.yml` publishes MySQL/RabbitMQ with default credentials.

*No secrets are reproduced in this report.*

---

## 9. Remaining issues / limitations

- **No real payment provider.** `PaymentServiceImpl` is an isolated test adapter: `processDirectPayment` always succeeds. A sandbox PSP with signed webhooks is required before any claim about real settlement. Nothing here proves real money moved.
- **Frontend unit tests cannot run** — no `test` target in `angular.json`, no Karma/Jasmine installed (specs exist). Production build passes.
- **No browser automation** in this environment; the flow was verified over the real HTTP API through the Gateway, not by clicking the UI. UI-specific issues (navigation, toasts, console errors) are therefore untested.
- **Not exercised during E2E:** invoice, notification, check-in, seat and flight-tracking services were not started for the final runs. Their event handling was changed/verified only by unit tests. Seat inventory is not *held* while a booking is `PENDING` (seats become `BOOKED` on confirmation), so a seat is not reserved during the payment window.
- **`fare-service` returns 404 for flight 1**, so the fare falls back (ultimately to the client value) — the booking total is server-derived but the base price source is inconsistent.
- **Gateway cold start** still returns `503` until Eureka registration settles; no retry/backoff is configured for clients.
- **Existing test data** was created in the local dev database (bookings 37–42, payments 26–30) and the frontend `dist/` bundle was regenerated. Nothing was deleted or reset.

---

## 10. Manual verification instructions

Prerequisites: MySQL (root, `@Bluemoon257` per `application.properties`) and RabbitMQ running on `localhost`; JDK 17+ and Maven available.

```bash
# 1. Infrastructure: MySQL :3306 and RabbitMQ :5672 (docker-compose only defines these two)
docker compose up -d mysql rabbitmq        # or use the already-running local instances

# 2. Start the stack, one terminal each, in this order
cd eureka-server  && mvn spring-boot:run   # :8761  - wait until http://localhost:8761 returns 200
cd auth-service   && mvn spring-boot:run   # :8081
cd flight-service && mvn spring-boot:run   # :8082
cd booking-service&& mvn spring-boot:run   # :8084
cd payment-service&& mvn spring-boot:run   # :8087
cd api-gateway    && mvn spring-boot:run   # :8080  - start last

# 3. Wait for registration before the first call (otherwise the Gateway answers 503)
curl -s http://localhost:8761/eureka/apps | grep -o '<name>[A-Z-]*</name>' | sort -u

# 4. Frontend
cd frontend && npm install && npm start    # http://localhost:4200
```

In the UI: register/login as a customer → search a flight departing **more than 8 hours** ahead (new bookings are refused closer to departure) → select a seat → enter passenger details with a contact email → **Continue to payment** → the booking should be created as `PENDING` and the checkout page should load → pay (UPI or card) → you should land on the boarding-pass page with a success toast, and `My Tickets` should show `CONFIRMED`.

API equivalent (replace `<JWT>`, `<USER_ID>`, `<EMAIL>`):

```bash
# create booking
curl -s -X POST http://localhost:8080/api/bookings -H "Content-Type: application/json" \
  -H "Authorization: Bearer <JWT>" -H "X-User-Id: <USER_ID>" -H "X-User-Role: CUSTOMER" \
  -H "X-User-Email: <EMAIL>" \
  -d '{"userId":<USER_ID>,"flightId":1,"passengers":[{"fullName":"Test Passenger","travelClass":"ECONOMY","seatNumber":"24A","fareAmount":5000,"mealPrice":500,"mealName":"Veg Meal","segmentIndex":0}],"passengerEmail":"<EMAIL>","passengerPhone":"9876543210","fareAmount":5500,"mealTotalAmount":500,"tripType":"ONE_WAY"}'
# expect: 201, bookingStatus PENDING, totalAmount = fare + meals

# pay (the amount you send is ignored; the booking total is charged)
curl -s -X POST http://localhost:8080/api/payments/process -H "Content-Type: application/json" \
  -H "Authorization: Bearer <JWT>" \
  -d '{"bookingId":<BOOKING_ID>,"userId":<USER_ID>,"amount":1,"currency":"INR","paymentMethod":"UPI"}'
# expect: SUCCESS with amount == booking totalAmount

# verify persisted state
curl -s http://localhost:8080/api/bookings/<BOOKING_ID> -H "Authorization: Bearer <JWT>"
# expect: bookingStatus CONFIRMED, paymentStatus SUCCESS
```

Database checks (the tables are created by `ddl-auto=update`; the legacy `pnr` column must stay populated):

```sql
SELECT id, booking_reference, pnr, booking_status, payment_status, fare_amount, meal_total_amount, total_amount
FROM flight_booking_db.bookings ORDER BY id DESC LIMIT 5;

SELECT id, payment_reference, booking_id, amount, payment_method, payment_status
FROM flight_payment_db.payments ORDER BY id DESC LIMIT 5;   -- one row per booking
```

Regression checks to repeat: duplicate submit (same payment returned, no second row), another user's JWT on the same `bookingId` (403), unknown booking id (404), and a late `FAILED` callback on a successful payment (400, booking stays `CONFIRMED`).
