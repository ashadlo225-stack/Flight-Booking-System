# Flight Booking System — Security Assessment Report

**Scope:** This repository and its local development environment only.
**Method:** Static code review + configuration inspection + non-destructive dynamic verification with synthetic accounts.
**Date:** 2026-10-13
**No source code was modified.** All dynamic tests used synthetic `pentest-*` accounts and the local dev MySQL/RabbitMQ.

---

## 1. Executive Summary

The system is a 13-module Spring Cloud microservice suite (Spring Boot 3.3.4, Spring Cloud 2023.0.3) behind a Spring Cloud Gateway, with an Angular 17 frontend, MySQL 8 and RabbitMQ.

**Overall posture: CRITICAL risk.** Only 2 of 12 backend services (auth-service, checkin-service) have any authentication/authorization. The remaining 10 services — including booking and payment — enforce nothing themselves; the only control is the API Gateway, which every service port bypasses. On top of that, two flaws in the public auth API allow **unauthenticated takeover of any account, including the ADMIN account**, and the JWT signing key is committed to Git, allowing **offline token forgery** (verified live against the running service).

Four dynamically verified critical issues each independently grant full system compromise:

| # | Verified Critical Issue | Impact |
|---|---|---|
| SEC-001 | Public `/api/auth/register` honors client-supplied `role` | Anyone self-registers as ADMIN |
| SEC-002 | `/api/auth/reset-password` skips token validation when token is absent | Password reset of any account (incl. admin) without any secret |
| SEC-003 | JWT HS256 secret committed to Git + hardcoded code fallback | Forge valid ADMIN JWTs offline for gateway, auth, checkin |
| SEC-004 | 10/12 services have zero security config | Direct unauthenticated access to booking/payment/seat/invoice/profile APIs |

Payment integrity is not enforced anywhere: a client-supplied amount of ₹1 was accepted and instantly marked `SUCCESS` with no gateway verification, refunds can be triggered by anyone, and bookings are auto-`CONFIRMED` without payment. Multiple live credentials are committed (Gmail SMTP app password, MySQL root passwords, RabbitMQ guest).

---

## 2. Attack Surface & Trust Boundaries

```
Browser (Angular :4200, token in localStorage)
   │  HTTPS? (no TLS anywhere — HTTP only)
   ▼
API Gateway :8080 ── JWT validation (shared HS256 secret) ── injects X-User-* headers
   │            ▲
   │            │ BYPASS: every service listens on 0.0.0.0 with NO auth
   ├─► AUTH           :8081  (Spring Security, but public register/reset flaws)
   ├─► FLIGHT         :8082  (none)
   ├─► SEARCH         :8083  (none)
   ├─► BOOKING        :8084  (none — trusts optional X-User-Id/Role headers)
   ├─► FARE           :8085  (none)
   ├─► SEAT           :8086  (none)
   ├─► PAYMENT        :8087  (none)
   ├─► INVOICE        :8088  (none)
   ├─► NOTIFICATION   :8089  (none; /notifications/support open at gateway)
   ├─► CHECKIN        :8090  (Spring Security + ownership checks — best of the set)
   ├─► PROFILE        :8091  (none)
   └─► FLIGHT-TRACKING:8092  (none)
Eureka :8761 (open registry)  Config-Server :8888 (serves config incl. secrets, no auth)
MySQL :3306 (root/root exposed on 0.0.0.0)  RabbitMQ :5672/:15672 (guest/guest)
```

Trust boundaries that are **not** enforced: gateway→service (services trust the network), service→service Feign calls (no mTLS/identity), RabbitMQ publishers (any publisher is trusted), config/registry (no auth).

---

## 3. Findings

Severity uses CVSS-informed classification. "V" = dynamically verified, "S" = static/code-review evidence.

### CRITICAL

**SEC-001 — Public registration accepts arbitrary role (privilege escalation) — V, high confidence**
- `auth-service/.../service/UserServiceImpl.java` `register()` (~L60): `user.setRole(request.getRole() != null ? request.getRole() : Role.CUSTOMER)`; `dto/RegisterRequest.java` exposes `private Role role;`
- Repro: `POST /api/auth/register {"fullName":"X","email":"x@t.local","password":"Test1234!","role":"ADMIN"}` → token issued with `"role":"ADMIN"`; `GET /api/auth/users` with that token returns the full user list (verified live).
- Expected: README claims registration "Always creates CUSTOMER". Actual: any role incl. ADMIN.
- Impact: unauthenticated full admin compromise (user management, role changes, deletion).
- Remediation: never bind `role` from public registration; hardcode `Role.CUSTOMER` server-side; ignore unknown fields (`@JsonIgnoreProperties` / DTO without role).
- Regression test: register with `"role":"ADMIN"`; assert persisted role is `CUSTOMER` and role-management endpoints return 403.

**SEC-002 — Password reset without token (account takeover of any user) — V, high confidence**
- `UserServiceImpl.resetPassword()` (~L251-271): token is validated only `if (request.getToken() != null && !request.getToken().trim().isEmpty())` — an absent/empty token skips all checks.
- Repro: register synthetic victim → `POST /api/auth/reset-password {"email":"<victim>","newPassword":"Hacked1234!"}` (no token) → `200 Password has been reset successfully` → login with attacker password succeeded (verified live).
- Impact: unauthenticated takeover of **any** account including `admin@example.com`.
- Remediation: require a non-expired, single-use reset token unconditionally; reject otherwise.
- Regression test: reset without token → 400/401; with valid token → 200; reuse of consumed token → 400.

**SEC-003 — JWT signing secret committed to Git with hardcoded fallbacks; offline token forgery — V, high confidence**
- Secret `9a61f56cbd29…f000` in `auth-service/api-gateway/checkin-service application.properties`, `config-server/.../application.properties`, `scratch/`, **and as default values inside code**: `JwtTokenProvider.java` L18 (`@Value("${jwt.secret:9a61…}")`), gateway `JwtUtil.java` L15, checkin `JwtTokenProvider.java` L15.
- Repro: token HMAC-SHA256-signed offline with the committed secret, claiming `admin@example.com`/`role:ADMIN`, was accepted by live `GET /api/auth/me` (verified).
- Impact: forge arbitrary identities/roles for gateway + auth + checkin; full system compromise; no secret rotation possible while in Git history.
- Remediation: rotate secret; load from env/secret manager (no code default); purge Git history; prefer asymmetric keys (RS256/ES256) so services verify without sharing a signing key; plan token revocation.
- Regression test: service must fail fast at startup if `JWT_SECRET` env var missing.

**SEC-004 — Ten of twelve services have no authentication or authorization at all — V, high confidence**
- `spring-boot-starter-security` present only in auth-service and checkin-service poms. Booking, payment, seat, fare, flight, search, invoice, notification, profile, flight-tracking accept any request on their ports (verified: `GET :8084/api/bookings` → 200 with no header; `GET :8084/api/bookings/admin/pending-refunds` → 200; `GET :8087/api/payments` → 200).
- Gateway is the sole control; all services bind 0.0.0.0 and register in an open Eureka, so any host that can reach the network calls them directly. Gateway path rules are also path-prefix based and easy to misalign (e.g. discovery-locator routes).
- Remediation: add Spring Security + JWT validation to **every** service (defense in depth); bind services to internal interfaces/networks; remove public exposure of service ports; mutual TLS or signed internal headers for east-west calls.
- Regression test: integration test per service asserting unauthenticated requests → 401 on every non-public route.

### HIGH

**SEC-005 — Broken object-level authorization (BOLA/IDOR) across booking, payment, invoice, profile — V**
- `BookingController`: `GET /{id}`, `GET /reference/{ref}`, `GET /user/{userId}`, `PUT /{id}`, `DELETE /{id}` perform no ownership check (`BookingServiceImpl.getBookingById/…` never compare `userId`). Verified 200 unauthenticated for `GET /api/bookings`, `GET /api/bookings/user/1`.
- `PaymentController.getAllPayments/getPaymentById`, `InvoiceController` (`/user/{userId}`, `/booking/{id}`), `ProfileController` (`/user/{userId}`, `GET` list, `DELETE /{id}`) — same pattern.
- Impact: mass disclosure of PII (names, DOB, email, phone, passport, seats, fares) and unauthorized modification/deletion of any booking/profile.
- Remediation: derive identity from verified JWT (`X-User-Id` only after gateway/service validation); enforce ownership in the service layer; staff roles for manifest/list endpoints.
- Regression test: user A fetching/updating/deleting user B's booking by ID → 403/404.

**SEC-006 — Payment integrity: client-controlled amounts, instant SUCCESS, no idempotency — V**
- `PaymentServiceImpl.processDirectPayment()`: accepts client `amount`, sets `paymentStatus="SUCCESS"` immediately; no payment-gateway call or signature verification. Verified: `POST :8087/api/payments {"amount":1.00,...}` → `201 … "paymentStatus":"SUCCESS"`.
- `BookingServiceImpl.confirmBookingByIdOrReference()`: marks booking `CONFIRMED`/`SUCCESS` from an unauthenticated HTTP call with arbitrary `paymentId` (default `1`); payment-service calls it via plain `HttpURLConnection` with no auth (`syncConfirmBooking`).
- `createBooking()` auto-confirms bookings (`hasIssues` is effectively always false → `CONFIRMED` + `SUCCESS` without any payment).
- Refunds: `POST /payments/{id}/refund` executes for anyone (verified: dev payment PAY1001 marked REFUNDED unauthenticated); `requestCancellation` auto-executes instant refunds with fabricated NEFT references.
- Impact: goods/services for ₹1, free cancellations/refunds, forged financial records; duplicate charges/booking races due to missing idempotency keys.
- Remediation: server-side order totals from fare-service only; integrate a PSP in sandbox with webhook signature verification; move confirm/cancel to authenticated internal endpoints; idempotency keys on create-payment; never fabricate refund references.
- Regression test: creating a payment with an arbitrary amount must not confirm a booking without a verified PSP callback; duplicate POSTs with same idempotency key create one payment.

**SEC-007 — Refund/cancellation approval endpoints never verify role — V (code + dynamic)**
- `BookingController.reviewRefundByAdmin()` / `reviewCancellationBySupport()` take `@RequestHeader(value="X-User-Role", required=false)` and pass it through; service methods never check the role. Verified: unauthenticated `POST /api/bookings/1/admin-review` reached business logic (HTTP 400 = wrong state, **not** 401/403).
- Ownership checks in `requestCancellation`/`cancelBookingWithRefund` are skipped whenever `X-User-Id` is absent (`required=false`).
- Impact: anyone who reaches the service approves refunds/cancellations; a CUSTOMER reaching it via gateway also passes because role is never validated.
- Remediation: `@PreAuthorize("hasRole('ADMIN')")` on admin-review, `hasAnyRole('ADMIN','SUPPORT')` on support-review; make identity headers mandatory and gateway-verified.
- Regression test: CUSTOMER and unauthenticated calls to admin-review/support-review → 403.

**SEC-008 — Password reset token disclosed in API response; weak token; no rate limiting — V**
- `forgotPassword()` returns `"Token: B2AF690A"` in the HTTP response (verified), defeating email-channel verification; token is 8 hex chars (~32 bits), 15-min TTL, no attempt limiting; no throttling on login either (12 rapid failures all returned 401, no 429).
- Impact: trivial reset-token interception/brute force; credential stuffing.
- Remediation: never echo tokens; long random single-use tokens; rate-limit and lock out (Bucket41/Spring Security), constant-time comparison.

**SEC-009 — Live credentials committed to the repository — V**
- **Gmail SMTP app password** committed in plaintext in `notification-service/src/main/resources/application.properties` (value redacted here — rotate immediately; full mailbox send-as access).
- MySQL root passwords `[redacted]` (13+ files), `[redacted]` (config-server defaults), `[redacted]` (in Git history); RabbitMQ `guest/guest` everywhere; seeded admin password `Password123` in config; README documents real credentials.
- Remediation: rotate all exposed credentials now; move to env vars/secret manager; pre-commit secret scanning (gitleaks/trufflehog); scrub history; per-service DB users with least privilege (never root).

**SEC-010 — Stored XSS in admin report printing — S, medium-high confidence**
- `admin-dashboard.component.ts` (~L636) and `fleet-console.component.ts` (~L529) build HTML via template literals from server data (passenger names, emails, phones — attacker-controlled at registration/booking) and `document.write` it into a same-origin popup; no escaping.
- Impact: a customer sets their name to an HTML/JS payload; when staff opens the printable manifest/report, the script runs in the staff origin and can steal the admin token from `localStorage`.
- Remediation: escape all interpolations (or DOM APIs); strict CSP; prefer `window.print()` on sanitized DOM.

### MEDIUM

**SEC-011 — Weak default accounts and password policy** — `DataInitializer` seeds 5 accounts (`admin@…`, `customer@…`, `support@…`, `airport@…`, `aircraft@…`) all with `Password123`; `app.seed.admin.enabled=true` in shipped config; password policy is `@Size(min=6)` only. Disable seeding outside dev; enforce complexity + breach-list checks.

**SEC-012 — Client-influenced pricing** — `BookingServiceImpl.resolveClassFare()` falls back to the client-supplied `fareAmount` when fare-service is unreachable; meal prices are taken from the request and summed into totals (negative values reduce `totalAmount`). Always price server-side; reject on fare-service failure; validate non-negative meal prices.

**SEC-013 — Docker/infrastructure exposure** — `docker-compose.yml` publishes MySQL `3306:3306` (root/root) and RabbitMQ `5672/15672` to all interfaces; JDBC URLs use `useSSL=false`; every service connects as MySQL `root`. Bind to 127.0.0.1, use strong per-service credentials, enable TLS, drop management ports.

**SEC-014 — Unauthenticated message-driven state changes** — `BookingEventListener` confirms bookings on any `PaymentSuccessfulEvent` published to `booking.events.queue`; `PaymentEventListener` auto-refunds on `BookingCancelledEvent`. With shared `guest` AMQP access (and the exposed broker), anyone can confirm bookings or trigger refunds; no schema/version validation on payloads. Use per-service vhosts/users, TLS, and validated event schemas.

**SEC-015 — Seat reservation race conditions** — `SeatServiceImpl` uses JVM `synchronized` check-then-act (breaks with >1 instance, no DB constraint), and `bookSeat()` allows `HELD → BOOKED`, letting a third party take over another user's held seat; booking-service also checks seats via Feign without any lock. Use DB-level locking/unique constraints (`flight_id, seat_number` with status guard) or atomic UPDATE ... WHERE status='AVAILABLE'.

**SEC-016 — Config Server and Eureka unauthenticated** — Config Server (:8888) serves the full config tree (including secrets) with no auth; Eureka (:8761) is open, enabling service spoofing (register a malicious instance and intercept traffic). Add Spring Security basic auth to both, restrict ports to localhost/internal network.

**SEC-017 — CORS misconfiguration** — auth-service `SecurityConfig.corsConfigurationSource()` allows origin pattern `"*"` together with `allowCredentials(true)` (and then `.cors().disable()` makes the bean dead code — inconsistent); gateway allows `http://localhost:*` with credentials. Restrict to explicit origins; never combine wildcards with credentials.

### LOW / INFORMATIONAL

- **SEC-018 JWT lifecycle**: 24h expiry, no revocation/blacklist, logout is stateless (likely a no-op), refresh issues long-lived chains without rotation. Add jti denylist or short-lived tokens + rotating refresh.
- **SEC-019 PNR predictability**: `BK-` + 8 hex chars (~32 bits) plus sequential numeric IDs; PNRs are bearer secrets for booking lookup. Increase entropy; require auth for lookup.
- **SEC-020 Sensitive data in logs**: bank account last-4/IFSC/holder and refund details logged and persisted in `adminRemarks`; PII emails/phones logged across services; `show-sql=true` prints full rows. Redact; disable SQL logging in shared envs.
- **SEC-021 Frontend**: token + profile in `localStorage` (XSS → theft, SEC-010 makes this real); `verifyEmail()` in auth-service is a no-op; Angular route guards are UX only (backend now partially enforces — extend SEC-004).
- **SEC-022 Dependency posture**: `npm audit` → **63 vulnerabilities (2 critical, 36 high, 21 moderate, 4 low)** — all in the dev/build chain (`piscina` RCE gadgets, `tar` path traversal, `webpack-dev-server`) via `@angular-devkit/build-angular`; fix requires Angular upgrade. Spring Boot 3.3.4 is past OSS EOL — move to 3.5.x; `jjwt` 0.11.5 is deprecated — move to 0.12.x. No runtime npm packages ship to browsers, so browser risk is low; build-server risk is real.
- **SEC-023 Health endpoints**: `management.endpoint.health.show-details=always` on every service discloses component details.
- **Info**: `spring.jpa.hibernate.ddl-auto=update` in production-bound config risks schema drift; no TLS anywhere (HTTP-only internal + external traffic).

---

## 4. What Worked Well

- BCrypt password hashing; auth-service and checkin-service use stateless JWT filter chains with method security.
- checkin-service consistently enforces ownership via `@AuthenticationPrincipal UserPrincipal` and role-based `@PreAuthorize` (best-implemented service; use it as the template).
- Gateway strips/overwrites client-supplied `X-User-*` headers on authenticated routes.
- No committed `dist/` build artifacts or source maps.
- Booking references use UUID-derived tokens (adequate entropy if lengthened).

---

## 5. Automated Checks — Tools, Commands, Limitations

| Check | Tool/Version | Result |
|---|---|---|
| Frontend deps | npm audit (npm bundled w/ Node 24.20.0) | 63 vulns: 2 critical, 36 high, 21 moderate, 4 low — dev-chain dominated |
| Secret scan | git grep over all revisions + working tree | Confirmed live credentials (SEC-009); secrets also in Git history |
| SAST | Manual pattern review (injection sinks, security configs, authz annotations, logging) | Findings above; no `NativeQuery`/string-concatenated SQL found — JPA/JPQL used consistently (SQLi risk low) |
| Dynamic | curl-based authz probes vs. locally running auth/booking/payment services | 10 scenarios, all critical findings reproduced (see §1) |
| Not run | OWASP ZAP baseline | Services are not persisted locally; requires approved target — **request approval to run against a staged instance** |
| Not run | OWASP Dependency-Check (Maven) | Needs NVD data download; offline run not performed — recommend CI integration |
| Not run | Container image scan | No built images present (only base `mysql:8.0`, `rabbitmq:3-management`) |
| Not run | Existing unit/integration test suites (`mvn test`) | Skipped to avoid scope creep; contains some security-related tests (e.g. `UserServiceImplTest`) worth running in CI |

---

## 6. Test Results Summary

**Passed (unauthorized action correctly rejected):** unauthenticated `GET /api/auth/me` → 401 (auth-service only); negative RBAC paths in auth-service (`/api/auth/users/**` → 403 for non-admin, per code review).

**Failed (vulnerability confirmed):** SEC-001, SEC-002, SEC-003, SEC-004, SEC-005, SEC-006, SEC-007, SEC-008 (all dynamically verified except SEC-010/SEC-005 parts marked static).

**Blocked / not run:** ZAP baseline (no running full-stack target; approval needed), dependency-check (offline), image scan (no images), gateway-level dynamic tests (gateway not started; gateway findings are code-review-based), checkin-service end-to-end (needs booking/flight/seat stack).

**Test side effects (disclosed):** synthetic users `pentest-*@test.local` created in local `flight_auth_db`; one synthetic payment (₹1, bookingId 999999) inserted into local `flight_payment_db`; dev seed payment `PAY1001` (id=1) was set to `REFUNDED` during the unauthenticated-refund proof, and a `PaymentRefundedEvent` was published to RabbitMQ (no consumers were running; no downstream data changed). All test services were stopped afterwards; nothing outside local dev was touched.

---

## 7. Prioritized Remediation Plan

**P0 — immediate (this week)**
1. Rotate the JWT secret; remove code fallbacks; purge secrets from Git history (SEC-003).
2. Rotate the Gmail SMTP app password and all DB passwords; stop committing credentials (SEC-009).
3. Force `role=CUSTOMER` in public registration (SEC-001).
4. Make the reset token mandatory, single-use, and stop returning it in responses (SEC-002, SEC-008).

**P1 — next sprint**
5. Add Spring Security + JWT validation to every service; make gateway one of several enforcement layers (SEC-004).
6. Enforce object-level authorization (ownership) and role checks on all booking/payment/invoice/profile/checkin endpoints (SEC-005, SEC-007).
7. Fix payment integrity: server-side pricing, PSP sandbox + signed webhooks, idempotency keys, authenticated confirm/refund (SEC-006, SEC-012).
8. Escape admin report rendering; add CSP (SEC-010).
9. Rate-limit login/reset/registration (SEC-008).

**P2 — hardening**
10. Auth for Config Server/Eureka; internal-only ports; Docker credential fixes (SEC-013, SEC-016).
11. DB-level seat locking + HELD-state fix; RabbitMQ user/vhost isolation + event validation (SEC-014, SEC-015).
12. CORS tightening, token revocation/refresh rotation, log redaction, disable seed users outside dev (SEC-011, SEC-017, SEC-018, SEC-020).
13. Upgrade Spring Boot 3.5.x / jjwt 0.12.x / Angular toolchain; add gitleaks + OWASP Dependency-Check + ZAP baseline to CI (SEC-022).

---

## 8. Residual Risk Statement

Until P0 items are complete, **anyone with network or repository access can take over any account (including ADMIN), forge JWTs, read or delete any customer's booking/PII, and manipulate payments, refunds, and bookings without authentication.** Even after P0, P1 gaps (per-service authz, payment integrity) leave customer data and financial flows exposed to authenticated low-privilege abuse. This assessment did not exercise the gateway, checkin-service, or messaging paths dynamically, and did not include ZAP/DAST or dependency scanning of Java artifacts; those areas should be re-assessed after remediation. This was a black-box-assisted code review of a single-developer-stage codebase — treat it as a baseline, not a guarantee: unknown issues (business-logic, concurrency, supply chain) likely remain.
