# SkyWings Customer Support Ticket Workflow — Implementation & Verification Report

Date: 2026-10-13
Branch: `master` (no commits created — the working tree is left uncommitted for review)

---

## 1. Original issue and reproduced behaviour

The customer help desk page could raise a support ticket, but nothing on the support side
could act on it:

* **Raise a ticket** — `POST /api/notifications/support/ticket` existed and returned
  `{ ticketId: "TKT-…" }`. The handler in `SupportController` collected submissions into an
  **in-process `static` list** inside the controller: no JPA entity, no table, no repository,
  no service layer, no statuses, priorities, categories, comments or assignment fields, and
  nothing that survived a service restart.
* **The identity used for the ticket came from the request body** (`name`, `email`, and an
  optional `pnr`), so the server had no way to tell who really owned a submission.
* **No read API existed** for anything except the current process: no "my tickets", no ticket
  detail, no conversation history, no support-side listing, no counts.
* The Angular route `/support/console` existed but the page was a **passenger bookings ledger**
  (`BookingService.getAllBookings()` → E-Ticket links). There was no ticket queue, no ticket
  detail, no status control, no reply box.
* The API gateway's `OPEN_ENDPOINTS` list contained `/api/notifications/support/**`, so ticket
  calls were treated as public.

Net effect: a passenger could "submit" a ticket and receive a reference, but the ticket was
unreachable from support, was lost on restart, and could not be tracked, answered, prioritised,
assigned, resolved or closed.

> Version-control note: `notification-service/`, `api-gateway/` and `frontend/src/` are **not
> tracked** by this repository (the repo has 3 commits and 0 tracked files under those paths),
> so a before/after `git diff` for the removed legacy handler cannot be produced. The behaviour
> above was captured during the inspection phase of this task.

## 2. Root cause

| # | Root cause | Consequence |
|---|-----------|-------------|
| 1 | Tickets were stored in a controller-local `static` list instead of a database | Tickets were invisible to any other process/endpoint and lost on restart |
| 2 | No ticket domain model (status / priority / category / assignment / messages) | No lifecycle was defined anywhere, so no action could be validated |
| 3 | Customer identity was taken from the request body | Ownership was meaningless; any caller could claim any identity |
| 4 | No support-side endpoints and no role check | Support had nothing to list, read or mutate |
| 5 | `/support/console` implemented only the bookings ledger | The support UI had no ticket surface at all |
| 6 | Ticket paths were whitelisted as anonymous at the gateway | Ticket calls did not even need a session |

## 3. Existing implementation reused (no duplicate system)

* **Service & database**: the existing `notification-service` (port 8089, MySQL
  `flight_notification_db`), its `GlobalExceptionHandler` / `ErrorResponse` conventions, its
  `NotificationService.sendHtmlNotification(...)` email pipeline, and Hibernate
  `ddl-auto=update` schema management.
* **Entity naming**: the new JPA entities keep the pre-existing column contract used by the
  legacy page (`user_id`, `subject`, `message`/`description`, `status`), extended with category,
  priority, booking reference, assignment and timestamps.
* **Payload compatibility**: `CreateTicketRequest` keeps `@JsonAlias({"message"})` and
  `@JsonAlias({"pnr"})`, and `POST …/ticket` remains as an alias of `POST …/tickets`, so the
  previously shipped customer page keeps working.
* **Auth**: the same HS256 `jwt.secret` already shared by `auth-service`, the gateway and the
  other services; no new identity provider, no new messaging infrastructure.
* **Frontend**: the existing standalone-component + Tailwind/SkyWings design system, the
  existing `AuthService` (`isAdmin`, `isSupport`, `isStaff`), `ToastService`,
  `StatusBadgeDirective`, `CurrencyFormatterPipe`, `staffGuard`, the existing
  `/support/console` route and the existing customer help-desk page (FAQ/chat/contact form were
  left intact; the fake ticket list was replaced by real data).
* **Notifications**: the existing Gmail SMTP-backed `NotificationService`; ticket operations do
  **not** depend on SMTP success (see §7).

## 4. Files changed

### notification-service (new domain, persistence, API)

| File | Purpose |
|------|---------|
| `entity/SupportTicket.java` | Ticket aggregate (reference, customer, category, subject, description, priority, status, booking ref, agent, reopen count, timestamps) |
| `entity/SupportTicketMessage.java` | Conversation entry (author id/name/role, body, `internal_note` flag, timestamp) |
| `entity/TicketStatus.java` | Lifecycle enum + `allowedNextStatuses()`, `canTransitionTo()`, `isReopenable()`, `acceptsMessages()` |
| `entity/TicketPriority.java`, `entity/TicketCategory.java`, `entity/TicketAuthorRole.java` | Priority, category and author-role enums shared by DB, DTOs and UI |
| `repository/SupportTicketRepository.java` | Filtered/sorted/paged search, status grouping counts, assignment counts |
| `repository/SupportTicketMessageRepository.java` | Conversation reads + public message counts |
| `dto/CreateTicketRequest.java` | Validated submission (legacy aliases kept) |
| `dto/SupportTicketResponse.java` | Ticket payload (`messages` only on detail, `allowedTransitions` only for agents) |
| `dto/SupportTicketMessageResponse.java` | Message payload |
| `dto/TicketPageResponse.java` | Server-side pagination envelope |
| `dto/TicketDashboardResponse.java` | KPI counts |
| `dto/TicketReplyRequest.java`, `dto/TicketStatusUpdateRequest.java`, `dto/TicketAssignmentRequest.java` | Validated action payloads |
| `security/JwtIdentityVerifier.java` | Verifies the bearer JWT signature and extracts id/email/name/role |
| `security/RequestIdentity.java` | Authenticated principal + role normalisation (`ADMIN`/`ROLE_ADMIN`), `isTicketAgent()` |
| `security/TicketIdentityResolver.java` | Resolves the caller from the `Authorization` header only |
| `service/SupportTicketService.java`, `service/SupportTicketServiceImpl.java` | Lifecycle, ownership, duplicates, pagination, dashboard, notifications |
| `service/TicketNotificationDispatcher.java` | Best-effort, `REQUIRES_NEW` email dispatch |
| `controller/SupportTicketController.java` | All ticket endpoints (customer + support) |
| `exception/InvalidTicketStateException.java`, `BadRequestException.java`, `ForbiddenException.java`, `UnauthorizedException.java` | Typed errors mapped to 409/400/403/401 |
| `exception/GlobalExceptionHandler.java` | *modified*: maps the new exceptions (401/403/409) |
| `controller/SupportController.java` | *modified*: legacy in-memory ticket handler removed; FAQ/topics/chat kept unchanged |
| `src/main/resources/application.properties` | *modified*: shared `jwt.secret` (plus existing SMTP timeouts) |
| `pom.xml` | *modified*: `jjwt-api` / `jjwt-impl` / `jjwt-jackson` |
| `src/test/java/.../service/SupportTicketServiceImplTest.java` | 31 new unit tests |
| `src/test/java/.../security/TicketIdentityResolverTest.java` | 6 new unit tests |

### api-gateway

| File | Purpose |
|------|---------|
| `src/main/java/com/flight/gateway/filter/JwtAuthenticationFilter.java` | *modified*: ticket paths removed from `OPEN_ENDPOINTS` (they now require a valid JWT) and client-supplied `X-User-Id`/`X-User-Name`/`X-User-Role`/`X-User-Email` headers are stripped before forwarding, so identity cannot be forged |

### frontend (Angular)

| File | Purpose |
|------|---------|
| `src/app/core/models/support-ticket.models.ts` | *new*: ticket types, statuses, categories, labels, filters |
| `src/app/core/services/support-ticket.service.ts` | *new*: all ticket API calls |
| `src/app/features/admin/support-console/support-console.component.ts` | *modified*: ticket console logic (dashboard, filters, pagination, detail, reply, status, assignment, confirmations, busy flags) |
| `src/app/features/admin/support-console/support-console.component.html` | *modified*: Tickets tab (KPI cards, filter bar, queue table, pagination, detail drawer) while keeping the Bookings ledger |
| `src/app/features/support/customer-support/customer-support.component.ts` | *modified*: real "My Tickets" (list, detail, reply, reopen) replacing the fake fallback; submission now persists |
| `src/app/features/support/customer-support/customer-support.component.html` | *modified*: My Tickets tab UI (list, detail, conversation, reply box, reopen) |

Nothing else in the repository was intentionally touched. Files under `frontend/src` with other
timestamps (`flight.models.ts`, `admin.service.ts`, `admin-dashboard.*`, `fleet-console.*`) were
changed by earlier unrelated work in this workspace and are **not** part of this feature.

## 5. Database changes / migrations

No migration tool is used in this service; Hibernate `spring.jpa.hibernate.ddl-auto=update`
created two tables in the existing `flight_notification_db` (no existing table or volume was
dropped or altered destructively):

**`support_tickets`** — `id`, `ticket_reference` (unique), `user_id`, `customer_name`,
`customer_email`, `category`, `subject`, `description`, `priority`, `status`,
`booking_reference`, `assigned_agent_id`, `assigned_agent_name`, `reopen_count`,
`created_at`, `updated_at`, `resolved_at`, `closed_at`.

**`support_ticket_messages`** — `id`, `ticket_id` (FK), `author_id`, `author_name`,
`author_role`, `body`, `internal_note`, `created_at`.

Rows created while testing (left in place, nothing deleted): tickets `SKY-SUP-333197`
(IN_PROGRESS) and `SKY-SUP-964968` (IN_PROGRESS, 18 messages), plus regression bookings
`BK-B6A1D6DC` / `BK-D1948334` and their payments.

## 6. API endpoints and lifecycle / authorization rules

Base path: `/api/notifications/support/tickets` (gateway route `notification-service`, alias
`/notifications/support/tickets`).

| Method | Path | Who | Purpose |
|--------|------|-----|---------|
| POST | `/tickets` (alias `/ticket`) | any authenticated user | create a ticket; owner = JWT `userId` |
| GET | `/tickets/my` | authenticated user | own tickets only |
| GET | `/tickets/{ref}` | owner or support/admin | detail + conversation |
| POST | `/tickets/{ref}/messages` | owner or support/admin | reply; support may set `internalNote` |
| POST | `/tickets/{ref}/reopen` | owner or support/admin | reopen a RESOLVED/CLOSED ticket |
| GET | `/tickets` | support/admin | search, status/priority/category/assignment filters, sort, page, size |
| GET | `/tickets/dashboard` | support/admin | live KPI counts |
| PATCH | `/tickets/{ref}/status` | support/admin | lifecycle transition (+ optional public note) |
| POST | `/tickets/{ref}/assign` | support/admin | assign to caller/agent, `{"unassign":true}` to release |

**Lifecycle** (enforced server-side in `TicketStatus`, identical names in DB, DTOs and UI):

```
OPEN → IN_PROGRESS → AWAITING_CUSTOMER → IN_PROGRESS → RESOLVED → CLOSED
RESOLVED/CLOSED → IN_PROGRESS (reopen, max 3 per ticket)
```

* A no-op transition (X → X) and any unlisted transition are rejected with **409**.
* An unknown status value is rejected with **400**.
* A customer reply on `AWAITING_CUSTOMER` returns the ticket to `IN_PROGRESS`; a customer reply
  on `RESOLVED` reopens it (counted, capped at 3); a `CLOSED` ticket rejects new messages (409).
* The first agent reply on an `OPEN` ticket moves it to `IN_PROGRESS`; a status change by an
  unassigned ticket's agent auto-assigns it.
* Every status change, reply, assignment and reopen writes a persisted row (plus a SYSTEM
  timeline message), so the history survives reloads and restarts.
* **Authorization**: identity always comes from the verified JWT; customer endpoints never
  accept a caller-supplied id; support endpoints require the support or admin role; a
  cross-customer read returns **403** without disclosing whether the ticket exists; unknown
  references return **404**; internal notes are filtered out of every customer-facing response
  and never emailed to the customer; duplicate submissions (same customer + subject +
  description while an earlier ticket is still OPEN/IN_PROGRESS/AWAITING_CUSTOMER) return **409**.

## 7. Notifications

Ticket events reuse the existing `NotificationService.sendHtmlNotification(...)` (Gmail SMTP):
ticket received, new reply, status change, assignment change, reopen. Dispatch runs in its own
`REQUIRES_NEW` transaction and is wrapped in a try/catch that only logs a warning, so a mail
outage can never roll back a reply or a status change (the pre-existing service already logs a
`QUEUED` notification row when SMTP fails). No new broker, queue or service was introduced.

## 8. Automated test results

| Check | Command | Result |
|-------|---------|--------|
| notification-service (clean build) | `mvn -o -pl notification-service clean test` | **48/48 passed**, `BUILD SUCCESS` (43 main + 4 test sources compiled). New: `SupportTicketServiceImplTest` 31, `TicketIdentityResolverTest` 6 |
| Full reactor (16 modules) | `mvn -o test` | **BUILD SUCCESS**, all 16 modules, **211 tests, 0 failures, 0 errors** (auth 20, flight 18, search 6, booking 28, fare 16, seat 11, payment 22, invoice 15, notification 48, check-in 8, profile 11, tracking 8) |
| Angular production build | `npm run build` | **Success**, `Application bundle generation complete` (support-console chunk built; only the pre-existing `admin-dashboard.component.css` budget warning) |
| Angular unit tests (`ng test`) | — | **NOT RUN** (no tests were added for the new components; the Karma run was not executed) |

The new backend tests cover: creation, identity-from-token, priority/category parsing,
validation and duplicate rejection, ownership (own vs other customer vs agent), internal-note
filtering, the full lifecycle including invalid transitions, reopen limits, closed-ticket
message rejection, dashboard counts, pagination/sorting/filters, assignment/release, and
notification dispatch failures not affecting the operation.

## 9. Live verification

Stack: local MySQL 8 + RabbitMQ (both already running), `eureka-server`, `auth-service`,
`notification-service`, `api-gateway`, plus `flight/fare/seat/search/booking/payment` for the
regression pass, and the Angular dev server on `http://localhost:4200`.

### 9.1 Ticket workflow over HTTP (through the gateway)

Scripted end-to-end run, **79 checks, 0 failures**, executed twice (before and after a clean
rebuild): ticket `SKY-SUP-333197` and `SKY-SUP-964968`. Highlights (observed status codes):

```
[PASS] gateway rejects ticket list without a token                  -> HTTP 401
[PASS] gateway rejects a forged/garbage token                       -> HTTP 401
[PASS] notification-service rejects unauthenticated direct call     -> HTTP 401
[PASS] ticket created (by customer 13)                             -> HTTP 201
[PASS] owner is the authenticated caller                           -> customerId=13 (forged body id was 21)
[PASS] customer name is not taken from the body                    -> customerName=John Customer
[PASS] duplicate ticket rejected                                   -> HTTP 409
[PASS] blank subject / short description rejected                  -> HTTP 400
[PASS] unknown category rejected                                   -> HTTP 400
[PASS] another customer cannot read the ticket                     -> HTTP 403
[PASS] forged X-User-Id header does not change ownership           -> HTTP 200 (own tickets only)
[PASS] customer blocked on GET /tickets                            -> HTTP 403
[PASS] customer blocked on GET /tickets/dashboard                  -> HTTP 403
[PASS] customer blocked on PATCH /tickets/{ref}/status             -> HTTP 403
[PASS] customer blocked on POST /tickets/{ref}/assign              -> HTTP 403
[PASS] customer cannot create an internal note                     -> HTTP 403
[PASS] dashboard counts (computed, not hardcoded)                  -> total=1 open=1
[PASS] status filter + pagination + priority sort                  -> HTTP 200
[PASS] invalid status filter rejected                              -> HTTP 400
[PASS] support reply persisted / OPEN -> IN_PROGRESS                -> HTTP 200 status=IN_PROGRESS
[PASS] agent can assign the ticket to themselves                   -> agent=Support Agent
[PASS] internal note saved and flagged
[PASS] internal note is hidden from the customer                   -> customer visible messages=4, no leak
[PASS] IN_PROGRESS -> OPEN rejected                                -> HTTP 409
[PASS] no-op transition rejected                                   -> HTTP 409
[PASS] unknown status rejected                                     -> HTTP 400
[PASS] IN_PROGRESS -> AWAITING_CUSTOMER                            -> HTTP 200
[PASS] customer sees the support reply / canReply                  -> status=AWAITING_CUSTOMER
[PASS] customer reply pushes AWAITING_CUSTOMER -> IN_PROGRESS       -> HTTP 200
[PASS] IN_PROGRESS -> RESOLVED (+resolvedAt)                        -> HTTP 200
[PASS] dashboard resolved increased / open decreased                -> before 0/1 -> after 1/0
[PASS] customer can reopen a resolved ticket                        -> status=IN_PROGRESS reopenCount=1
[PASS] IN_PROGRESS -> CLOSED (+closedAt) / canReply=false           -> HTTP 200
[PASS] reply on a closed ticket rejected                            -> HTTP 409
[PASS] CLOSED -> AWAITING_CUSTOMER rejected                         -> HTTP 409
[PASS] CLOSED -> IN_PROGRESS allowed                                -> HTTP 200
[PASS] admin can read any ticket and release the assignment         -> HTTP 200 agent=None
[PASS] unknown reference returns 404
```

### 9.2 Persistence across a service restart

The `notification-service` process was terminated and restarted; the same ticket was re-read:

```
BEFORE restart: ref=SKY-SUP-333197 status=IN_PROGRESS messages=14 reopenCount=2 agent=None
AFTER  restart: ref=SKY-SUP-333197 status=IN_PROGRESS messages=14 reopenCount=2 agent=None
PERSISTENCE AFTER SERVICE RESTART: PASS
history roles: [CUSTOMER, SUPPORT, SYSTEM, ..., SYSTEM]
customer still sees only public messages: 13
```

### 9.3 Regression of the preserved features (through the gateway)

| Check | Result |
|-------|--------|
| `GET /api/flights` | 200, 562 flights (509 bookable) |
| `GET /api/fares/flight/1` | 200 |
| `GET /api/seats/flight/1/available` | 200, 35 seats |
| `POST /api/bookings` (real booking) | 201, `BK-D1948334` |
| `POST /api/payments` (real payment) | 201, `paymentStatus=SUCCESS`, `PAY-04045420` |
| `GET /api/bookings/reference/BK-D1948334` | `bookingStatus=CONFIRMED`, `paymentStatus=SUCCESS` |
| `GET /api/bookings/user/13` (customer) | 200, 15 bookings |
| `GET /api/payments` (admin) | 200, 27 payments |
| `GET /api/search/flights`, `GET /api/auth/users`, admin dashboard metrics | 200 |
| `GET /api/notifications/support/faq`, `POST /api/notifications/support/chat` | 200, answer returned (unchanged) |
| Booking/payment unit suites | 28 + 22 tests passed |

Scripted booking/payment check: **9 checks, 0 failures**.

### 9.4 Browser verification (real UI, live backend)

Support console (`/support/console`, admin session):

* KPI cards rendered from the database: `TOTAL TICKETS 2 (1 unassigned)`, `OPEN 0`,
  `IN PROGRESS 2`, `AWAITING CUSTOMER 0`, `RESOLVED 0 (0 closed)`, `ASSIGNED TO ME 0`.
* Queue table showed the real rows (`SKY-SUP-964968`, `SKY-SUP-333197`) with customer,
  category, booking ref, priority, status, agent and created/updated timestamps.
* Detail drawer showed the passenger description, customer/booking/agent/timestamp meta, the
  full conversation (including SYSTEM events) and the correct transition buttons for the
  current status.
* Typing a reply and pressing **Send Reply** issued `POST …/SKY-SUP-964968/messages → 200` and
  the message was persisted (verified again over the API: "UI verification: we have escalated
  this refund with the payment desk, reference UI-CHECK-1", author *System Administrator*).
* Pressing **Mark Awaiting Customer** issued `PATCH …/status`, persisted the change
  (`status=AWAITING_CUSTOMER`, agent auto-assigned) and the drawer immediately re-rendered with
  the AWAITING_CUSTOMER action set (`Mark In Progress / Resolved / Closed`); the KPI cards
  refreshed to `IN PROGRESS 1` / `AWAITING CUSTOMER 1`.

Customer help desk (`/support`, customer session, *My Tickets* tab):

* Tab badge read `My Tickets 2` (live count) and the list showed both tickets with their current
  statuses, category, priority, booking reference, message count and "Updated" timestamps.
* Opening `SKY-SUP-964968` showed status *Awaiting Customer*, the FULL conversation including
  both support replies, and the reply box — with `internalNoteVisible: false`: the internal note
  ("INTERNAL: escalate with the payment gateway…") was **not** present in the customer payload
  or the DOM.
* Sending a message from the customer UI issued
  `POST …/SKY-SUP-964968/messages → 200`; the ticket then read back as `IN_PROGRESS`
  ("Customer replied; ticket returned to the support queue") and the dashboard counts followed
  (`inProgress 2`, `awaitingCustomer 0`).

## 10. Known limitations and follow-up work

1. **IDE interference during the live run (environment, not a code defect).** Spring Tools for
   Eclipse is open on this workspace and its language server periodically rewrites
   `notification-service/target/classes` with an incomplete class set (the synthetic
   `SupportTicketServiceImpl$1` switch class was missing). A running instance then threw
   `NoClassDefFoundError: …SupportTicketServiceImpl$1` and the dashboard endpoint answered
   **500** until the service was restarted from a clean `mvn clean compile` output. The final
   verification used a pinned class snapshot (copied classes + Maven-resolved classpath) so the
   results above are stable; a normal `mvn clean compile` + `mvn spring-boot:run` works. Worth
   re-checking if a stale 500 reappears on the ticket dashboard while STS is running.
2. **Browser login form not automatable in this session.** The shared preview tab was repeatedly
   taken over by human input ("Browser action interrupted by human input"), so the login *form*
   was not driven by automation; sessions were established by injecting a JWT obtained from the
   real login API into the app's localStorage before exercising the two pages. The login API
   itself (200, JWT) and both role sessions were verified. A repeat run should click through the
   form when the tab is idle.
3. **Angular unit tests not run** (`ng test`) and no specs were added for the new components;
   the console and help-desk behaviour was verified end-to-end in the browser instead.
4. **Responsive layout** relies on the existing Tailwind breakpoints (`grid-cols-1 → md/xl`,
   full-width detail drawer on small screens) and was reviewed by markup only — no device or
   viewport emulation was performed.
5. **Email delivery to a real mailbox was not confirmed.** Dispatch is exercised through the
   existing SMTP pipeline; a mail failure only logs a warning (the dispatcher is mocked in the
   service tests, and its `REQUIRES_NEW` try/catch is what keeps ticket writes safe). The
   notification rows created when delivery fails were not inspected.
6. **Test data left in the database**: two support tickets (`SKY-SUP-333197`,
   `SKY-SUP-964968`), the second customer account `tasha.customer@example.com`, and two
   regression bookings/payments (`BK-B6A1D6DC`, `BK-D1948334`). No existing data was deleted.
7. **Not implemented (out of scope by design)**: rich-text replies, attachments, SLA timers,
   canned responses, agent-leader assignment (assignment is self/release only), ticket merging,
   and per-agent queues beyond the "Assigned to me" filter. Reopen is capped at 3 per ticket.
8. **Follow-ups worth doing**: an audit table for status changes, an agent roster endpoint so a
   supervisor can assign to a named agent, a customer-facing notification-centre entry for ticket
   events, and Cypress/Playwright specs for the two pages now that they are API-driven.
