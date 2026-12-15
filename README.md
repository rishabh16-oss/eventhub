# EventHub

![CI](https://github.com/<your-username>/eventhub/actions/workflows/ci.yml/badge.svg)

A RESTful event booking backend built with **Spring Boot**. Users browse events and book seats, organizers manage events, and admins oversee everything. The project focuses on clean layered architecture, stateless JWT security, and **safe seat booking under concurrent load**.

## Features

- **JWT authentication** with stateless sessions and BCrypt password hashing
- **Role-based access control** (`USER`, `ORGANIZER`, `ADMIN`)
- **Event management** with validation, pagination, sorting and keyword search
- **Seat booking and cancellation** with automatic seat count updates
- **Overbooking prevention** using pessimistic locking, verified by a concurrency test
- **Global exception handling** with consistent JSON error responses
- **DTO-based API** so entities and password hashes are never exposed

## Tech Stack

| Area | Technology |
|---|---|
| Language | Java 25 |
| Framework | Spring Boot 4 (Spring Web, Spring Data JPA, Spring Security) |
| Auth | JWT (JJWT 0.12) |
| Database | H2 (in-memory, development) |
| Validation | Jakarta Bean Validation |
| Build | Maven |
| Testing | JUnit 5, AssertJ |

## Architecture

```
com.rishabh.eventhub
├── config        Security configuration, JWT filter, dev data seeding
├── controller    REST endpoints (HTTP only, no business logic)
├── service       Business rules and transactions
├── repository    Spring Data JPA interfaces
├── entity        JPA entities (User, Event, Booking)
├── dto           Request and response objects
└── exception     Custom exceptions and global handler
```

**Request flow:** `Controller → Service → Repository → Database`, with a JWT filter authenticating each request before it reaches a controller.

## Getting Started

### Prerequisites

- Java 17 or higher (developed on Java 25)
- No separate Maven install needed (the Maven Wrapper is included)

### Run locally

```bash
git clone https://github.com/<your-username>/eventhub.git
cd eventhub
./mvnw spring-boot:run
```

On Windows use `mvnw.cmd spring-boot:run`. The API starts at `http://localhost:8080`.

### Development admin account

A default admin is created on startup for local development only:

| Email | Password |
|---|---|
| `admin@eventhub.com` | `Admin@12345` |

> **Note:** These credentials are for local development. Change them and move them to environment variables before any real deployment.

### Configuration

| Property | Description | Default |
|---|---|---|
| `jwt.secret` | Signing key, at least 32 characters (set via the `JWT_SECRET` env variable) | development placeholder |
| `jwt.expiration-ms` | Token lifetime in milliseconds | `3600000` (1 hour) |

The H2 console is available at `/h2-console` (JDBC URL: `jdbc:h2:mem:eventhubdb`). Data is in-memory and resets on every restart.

## API Overview
## API Documentation

Interactive Swagger UI is available at `http://localhost:8080/swagger-ui.html` when the app is running. Log in via `POST /api/auth/login`, click **Authorize**, and paste the token to try protected endpoints.

### Authentication

| Method | Endpoint | Access | Description |
|---|---|---|---|
| POST | `/api/auth/register` | Public | Register a new user (role `USER`) |
| POST | `/api/auth/login` | Public | Log in and receive a JWT |

Send the token on protected requests:

```
Authorization: Bearer <token>
```

### Events

| Method | Endpoint | Access | Description |
|---|---|---|---|
| GET | `/api/events` | Public | List events (paginated, searchable) |
| GET | `/api/events/{id}` | Public | Get one event |
| POST | `/api/events` | `ORGANIZER`, `ADMIN` | Create an event |
| PUT | `/api/events/{id}` | `ORGANIZER`, `ADMIN` | Update an event |
| DELETE | `/api/events/{id}` | `ORGANIZER`, `ADMIN` | Delete an event |

**Query parameters for `GET /api/events`:**

| Parameter | Default | Description |
|---|---|---|
| `keyword` | none | Matches title or venue, case-insensitive |
| `page` | `0` | Zero-based page number |
| `size` | `10` | Page size (capped at 50) |
| `sortBy` | `startTime` | One of `title`, `startTime`, `price`, `venue` |
| `direction` | `asc` | `asc` or `desc` |

Example: `GET /api/events?keyword=tech&page=0&size=5&sortBy=price&direction=desc`

### Bookings

All booking endpoints require authentication.

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/bookings` | Book seats for an event |
| GET | `/api/bookings/my` | List the logged-in user's bookings |
| DELETE | `/api/bookings/{id}` | Cancel one of your bookings |

### Example requests

**Register**
```json
POST /api/auth/register
{
  "name": "Rahul",
  "email": "rahul@example.com",
  "password": "mypassword123"
}
```

**Create an event** (organizer or admin token required)
```json
POST /api/events
{
  "title": "Tech Meetup",
  "description": "Monthly developer meetup",
  "venue": "Indore Hub",
  "startTime": "2027-03-15T18:00:00",
  "capacity": 50,
  "price": 199.99
}
```

**Book seats**
```json
POST /api/bookings
{
  "eventId": 1,
  "seats": 2
}
```

### Error responses

Errors return JSON with an appropriate status code:

| Status | Meaning |
|---|---|
| 400 | Validation failed, or the booking is invalid (for example, not enough seats) |
| 401 | Missing, invalid or expired token |
| 403 | Authenticated but not allowed (wrong role) |
| 404 | Resource not found |
| 409 | Conflict (for example, email already registered) |

```json
{ "error": "Only 3 seats left" }
```

## Design Decisions

### Preventing overbooking

A naive implementation reads the available seats, checks them, then saves. When two requests arrive at the same moment, both can read the same value and both succeed, which sells more seats than exist.

EventHub prevents this by locking the event row (`SELECT ... FOR UPDATE`) inside a transaction. A competing request waits until the first one commits, then reads the updated seat count.

`BookingConcurrencyTest` fires 30 simultaneous bookings at an event with 5 seats and asserts that exactly 5 succeed and 0 seats remain.

Alternatives considered:

| Approach | Trade-off |
|---|---|
| Pessimistic lock (used) | Always correct, requests queue under heavy contention |
| Optimistic lock (`@Version`) | No waiting, but conflicting requests fail and need retries |
| Atomic `UPDATE ... WHERE available_seats >= ?` | Fast and simple, but business rules live in SQL |

### Other decisions

- **Stateless JWT** keeps the server free of session storage. The trade-off is that a token stays valid until it expires.
- **Roles are never taken from client input.** Registration always creates a `USER`.
- **DTOs** keep the API contract separate from the database model.
- **Booking ownership** is checked on cancel, and another user's booking returns 404 so ids cannot be probed.
- **Whitelisted sort fields and a page size cap** protect against bad or abusive queries.

## Running Tests

```bash
./mvnw test
```

## Roadmap

- [x] Event CRUD with validation and global exception handling
- [x] Pagination, sorting and search
- [x] JWT authentication and role-based authorization
- [x] Booking and cancellation with transactions
- [x] Overbooking prevention with a concurrency test
- [x] Admin endpoint to promote users to `ORGANIZER`
- [x] Unit tests (Mockito) and controller tests (`@WebMvcTest`)
- [x] Swagger / OpenAPI documentation
- [ ] PostgreSQL/MySQL with dev and prod profiles
- [x] Docker and docker-compose
- [x] Event ownership (organizers manage only their own events)

## Author

**Rishabh**
[GitHub](https://github.com/<your-username>)
