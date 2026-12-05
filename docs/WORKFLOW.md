# SkyWings – Workflow & Architecture Guide

SkyWings is a flight booking platform built as **12 Spring Boot microservices** (Java 17, Spring Cloud) with an **Angular 20** frontend. This guide explains how the pieces fit together and how a request flows through the system. All diagrams are Mermaid and render directly on GitHub.

---

## 1. System architecture

```mermaid
flowchart TB
    User(["👤 User<br/>Customer / Admin / Support / Airport / Aircraft"])
    FE["🖥️ Angular 20 Frontend<br/>:4200"]
    GW["🚪 API Gateway<br/>Spring Cloud Gateway :8080<br/>JWT validation + CORS"]

    subgraph Infra["Infrastructure"]
        EU["🧭 Eureka Server :8761<br/>Service discovery"]
        CS["⚙️ Config Server :8888"]
        MQ[("🐇 RabbitMQ<br/>flight.exchange")]
        DB[("🗄️ MySQL 8<br/>one schema per service")]
    end

    subgraph Services["Business services"]
        AUTH["🔐 auth :8081"]
        FLT["✈️ flight :8082"]
        SRCH["🔎 search :8083"]
        BKG["🧾 booking :8084"]
        FARE["💲 fare :8085"]
        SEAT["💺 seat :8086"]
        PAY["💳 payment :8087"]
        INV["📄 invoice :8088"]
        NOTI["📧 notification :8089"]
        CHK["🛂 checkin :8090"]
        PROF["🙍 profile :8091"]
        TRK["📡 flight-tracking :8092"]
    end

    User --> FE --> GW
    GW -->|"lb:// via Eureka"| Services
    Services -. register .-> EU
    GW -. register .-> EU
    Services -. read config .-> CS
    Services <-->|events| MQ
    Services --> DB
```

**Key ideas**
- The browser only ever talks to the **API Gateway**. It checks the JWT and forwards `X-User-Id`, `X-User-Role` and `X-User-Name` headers to the services.
- Services find each other by name through **Eureka** (`lb://FLIGHT-SERVICE`, …).
- **Sync calls** use OpenFeign; **async events** use a RabbitMQ topic exchange (`flight.exchange`).
- Each service owns its own database schema (`flight_*_db`, scripts in `sql/`).

---

## 2. Gateway routing

| Path prefix | Service | Purpose |
|---|---|---|
| `/api/auth/**` | auth-service | Register, login, JWT, password reset |
| `/api/flights/**` | flight-service | Flights, airports, aircraft, schedules, meals |
| `/api/search/**` | search-service | Fast flight search (own read model) |
| `/api/fares/**` | fare-service | Pricing / fare rules |
| `/api/seats/**` | seat-service | Seat map, hold, book, release |
| `/api/bookings/**` | booking-service | Booking lifecycle, cancel, reschedule, boarding pass |
| `/api/payments/**` | payment-service | Pay, refund |
| `/api/invoices/**` | invoice-service | Invoice generation |
| `/api/notifications/**` | notification-service | Email / in-app notifications |
| `/api/checkins/**` | checkin-service | Online check-in |
| `/api/profiles/**` | profile-service | User profiles |
| `/api/flight-tracking/**` | flight-tracking-service | Live radar, delays, gates |

---

## 3. End-to-end customer journey

```mermaid
flowchart LR
    A["Register / Login"] --> B["Search flights"]
    B --> C["Pick flight + fare"]
    C --> D["Choose seats<br/>(seat is HELD)"]
    D --> E["Passenger details"]
    E --> F["Checkout + Payment"]
    F --> G{"Payment OK?"}
    G -- Yes --> H["Booking CONFIRMED<br/>Invoice + Email"]
    G -- No --> I["Booking FAILED<br/>Seats released"]
    H --> J["Online check-in"]
    J --> K["Boarding pass (QR)"]
    K --> L["Track flight live"]
    H -.-> M["Cancel / Reschedule<br/>→ Refund"]
```

Frontend routes that map to each step: `auth/login` → `flights/dashboard` → `booking/seats/:id` → `booking/passenger-details` → `booking/checkout` → `payment/checkout` → `tickets/my-tickets` → `tickets/boarding-pass/:reference` → `tracking/live-radar`.

---

## 4. Booking & payment sequence

```mermaid
sequenceDiagram
    autonumber
    actor U as Customer
    participant FE as Angular
    participant GW as API Gateway
    participant S as search-service
    participant SE as seat-service
    participant B as booking-service
    participant F as fare-service
    participant FL as flight-service
    participant P as payment-service
    participant MQ as RabbitMQ
    participant I as invoice-service
    participant N as notification-service

    U->>FE: Search flights
    FE->>GW: GET /api/search/...
    GW->>S: forward (JWT checked)
    S->>FL: Feign: flight details
    S->>F: Feign: fares
    S-->>FE: Results

    U->>FE: Select seat
    FE->>GW: POST /api/seats/{id}/hold
    GW->>SE: hold seat (time-limited)
    SE->>MQ: seat.held

    U->>FE: Confirm passengers + pay
    FE->>GW: POST /api/bookings
    GW->>B: create booking (PENDING)
    B->>F: Feign: price
    B->>FL: Feign: flight / meals
    B->>SE: Feign: validate seat
    B->>MQ: booking.created
    B->>P: Feign: create payment
    P->>MQ: payment.success / payment.failed

    MQ-->>B: payment.success
    B->>B: status = CONFIRMED
    B->>SE: book seat
    B->>MQ: booking.confirmed
    MQ-->>I: payment.success
    I->>I: generate invoice
    I->>MQ: invoice.generated
    MQ-->>N: all events (#)
    N-->>U: Email / in-app notification

    Note over B,MQ: payment.failed → booking.failed → seat.released
```

---

## 5. Event-driven messaging (RabbitMQ)

One topic exchange, `flight.exchange`. Producers publish a routing key; each service has its own queue bound to the keys it cares about.

```mermaid
flowchart LR
    subgraph Producers
        AUTHp["auth"]
        FLTp["flight"]
        BKGp["booking"]
        PAYp["payment"]
        SEATp["seat"]
        CHKp["checkin"]
        TRKp["flight-tracking"]
        INVp["invoice"]
    end

    EX{{"flight.exchange<br/>(topic)"}}

    subgraph Consumers
        BKGc["booking<br/>booking.events.queue"]
        INVc["invoice<br/>invoice.events.queue"]
        SRCc["search<br/>search.events.queue"]
        SEATc["seat<br/>seat.events.queue +<br/>seat.flight.created.queue"]
        PAYc["payment<br/>payment.events.queue"]
        NOTc["notification<br/>notification.events.queue"]
    end

    AUTHp -->|"auth.user.registered<br/>auth.password.reset"| EX
    FLTp -->|"flight.created / updated /<br/>deleted / rescheduled"| EX
    BKGp -->|"booking.created / confirmed /<br/>cancelled / rescheduled / failed"| EX
    PAYp -->|"payment.success / failed / refunded"| EX
    SEATp -->|"seat.held / booked / released"| EX
    CHKp -->|"checkin.completed"| EX
    TRKp -->|"tracking events"| EX
    INVp -->|"invoice.generated"| EX

    EX -->|"payment.success<br/>payment.failed<br/>checkin.completed"| BKGc
    EX -->|"payment.success<br/>booking.cancelled"| INVc
    EX -->|"flight.#"| SRCc
    EX -->|"flight.created<br/>booking.cancelled"| SEATc
    EX -->|"booking.cancelled"| PAYc
    EX -->|"# (everything)"| NOTc
```

| Event | Who reacts | What happens |
|---|---|---|
| `flight.created` | seat, search | Seats are auto-generated; flight is indexed for search |
| `flight.updated/deleted/rescheduled` | search | Search index kept in sync |
| `payment.success` | booking, invoice | Booking → CONFIRMED; invoice generated |
| `payment.failed` | booking | Booking → FAILED; seats released |
| `booking.cancelled` | payment, seat, invoice | Refund issued; seat released; credit/cancel invoice |
| `checkin.completed` | booking | Booking marked as checked in |
| `*` (all) | notification | Email / in-app message for the user |

---

## 6. Booking lifecycle

```mermaid
stateDiagram-v2
    [*] --> PENDING: create booking
    PENDING --> CONFIRMED: payment.success
    PENDING --> FAILED: payment.failed / hold expired
    CONFIRMED --> CHECKED_IN: checkin.completed
    CONFIRMED --> RESCHEDULED: reschedule
    RESCHEDULED --> CONFIRMED
    CONFIRMED --> CANCEL_REQUESTED: customer cancels
    CANCEL_REQUESTED --> CANCELLED: support approves
    CANCELLED --> REFUNDED: admin approves refund
    CANCELLED --> [*]: refund denied
    REFUNDED --> [*]
    FAILED --> [*]
    CHECKED_IN --> [*]
```

> Cancellation goes through a review step (support approves cancellation, admin approves refund), matching the `/cancellations/pending-support` and `/refunds/pending-admin` endpoints. Check `booking-service` for the exact status names.

### Seat hold lifecycle

```mermaid
stateDiagram-v2
    [*] --> AVAILABLE
    AVAILABLE --> HELD: hold (timer starts)
    HELD --> BOOKED: payment confirmed
    HELD --> AVAILABLE: timer expires / payment fails
    BOOKED --> AVAILABLE: booking cancelled
```

---

## 7. Roles & consoles

```mermaid
flowchart TB
    subgraph Roles
        C["CUSTOMER"]
        A["ADMIN"]
        S["SUPPORT"]
        AP["AIRPORT_ADMIN"]
        AC["AIRCRAFT_COMPANY_ADMIN"]
    end

    C --> C1["Search, book, pay, check-in,<br/>my tickets, profile, live radar"]
    A --> A1["admin/dashboard<br/>users, refunds, reports"]
    S --> S1["support/console<br/>tickets, cancellation approval"]
    AP --> AP1["airport/console<br/>airports, schedules, gates"]
    AC --> AC1["aircraft/console + fleet/console<br/>aircraft, fleet, flights"]
```

---

## 8. Security flow

```mermaid
sequenceDiagram
    actor U as User
    participant GW as API Gateway
    participant AU as auth-service
    participant SV as Any service

    U->>GW: POST /api/auth/login
    GW->>AU: forward (public route)
    AU-->>U: JWT (signed with JWT_SECRET)
    U->>GW: Request + Authorization: Bearer JWT
    GW->>GW: Validate signature + expiry
    GW->>SV: + X-User-Id, X-User-Role, X-User-Name
    SV->>SV: Role-based access check
    SV-->>U: Response
```

Secrets (`DB_PASSWORD`, `JWT_SECRET`, `ADMIN_SEED_PASSWORD`, mail credentials) live in `.env`, which is git-ignored. See `.env.example` and `SECURITY-AUDIT-REPORT.md`.

---

## 9. Local run order

```mermaid
flowchart LR
    D["docker compose up -d<br/>MySQL + RabbitMQ"] --> SQL["Load sql/*.sql"]
    SQL --> E["eureka-server :8761"]
    E --> G["api-gateway :8080"]
    G --> R["Remaining services"]
    R --> F["frontend: npm start :4200"]
```

Full commands are in the main [README](../README.md#run).

---

## 10. Tech stack

| Layer | Technology |
|---|---|
| Frontend | Angular 20, RxJS, lucide-angular, qrcode |
| Backend | Java 17, Spring Boot 3.5, Spring Cloud 2025.0 |
| Gateway / discovery | Spring Cloud Gateway, Eureka, Config Server |
| Sync communication | OpenFeign |
| Async communication | RabbitMQ (topic exchange) |
| Database | MySQL 8 (schema per service) |
| Auth | JWT, role-based access |
| Testing | JUnit (302 backend tests), Karma/Jasmine (35 frontend tests), Postman / `.http` collections |
| Infra | Docker Compose (MySQL + RabbitMQ) |
