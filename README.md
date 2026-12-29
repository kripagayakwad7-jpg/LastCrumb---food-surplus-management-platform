# LastCrumb

A food surplus management platform backend built with **Java 21**, **Spring Boot 4.1.4**, **Spring Security (JWT)**, **Spring Data JPA**, **PostgreSQL 17**, and **Flyway**.

## Prerequisites
- Java 21
- PostgreSQL 17 (with a `lastcrumb` database created)
- Docker (only needed when running Testcontainers integration tests)

## Environment Variables
Spring Boot **does not load `.env` files automatically**. Set these variables in your PowerShell session or IntelliJ Run Configuration (see `.env.example`):

| Variable | Example | Notes |
| --- | --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/lastcrumb` | PostgreSQL JDBC URL |
| `DB_USERNAME` | `lastcrumb` | DB user |
| `DB_PASSWORD` | *(local only)* | Never commit real passwords |
| `JWT_SECRET` | *(32+ random UTF-8 chars)* | Required at startup for HS256 JWT signing |
| `JWT_ISSUER` | `lastcrumb` | Optional (default `lastcrumb`) |
| `JWT_ACCESS_TOKEN_MINUTES` | `60` | Optional (default `60`) |
| `ADMIN_EMAIL` | *(optional)* | One-time admin bootstrap email (unset after first run) |
| `ADMIN_PASSWORD` | *(optional)* | One-time admin bootstrap password, 8–72 chars (unset after first run) |
| `DEV_SEED_PASSWORD` | *(optional, `dev` profile only)* | Password for the 10 seeded demo outlets & admin (8–72 chars) |

### Run Locally (PowerShell)
```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/lastcrumb"
$env:DB_USERNAME = "lastcrumb"
$env:DB_PASSWORD = "YOUR_LOCAL_PASSWORD"
$env:JWT_SECRET = "YOUR_32_PLUS_CHAR_RANDOM_SECRET_KEY"

.\gradlew.bat clean test
.\gradlew.bat bootRun
```

## Database Migrations
Flyway runs automatically on startup (`spring-boot-starter-flyway` + `flyway-database-postgresql`), and Hibernate uses `ddl-auto: validate`:
- `V1__init.sql` — `users`, `restaurants`, `food_listings`, `reservations`, partial unique index for max 1 active reservation per customer, rolling 30-day no-show index, and state/payment consistency checks.
- `V2__lowercase_email_constraint.sql` — normalizes emails and enforces `CHECK (email = lower(email))`.
- `V3__add_restaurant_version.sql` — adds `version` column for optimistic locking on `restaurants`.
- `V4__add_food_listing_version.sql` — adds `version` column so listing edits cannot overwrite concurrent reservation stock updates.
- `V5__add_reservation_unit_price.sql` — snapshots `unit_price` on `reservations` so later price edits do not change cash due at pickup.
- `V6__add_restaurant_hours_and_location.sql` — adds `opening_time`, `closing_time`, `latitude`, and `longitude` (with range/pair checks) on `restaurants`.

## Current API Slices
### Auth + JWT
| Method | Path | Auth | Notes |
| --- | --- | --- | --- |
| `POST` | `/api/v1/auth/register` | Public | `role` must be `CUSTOMER` or `RESTAURANT` (`ADMIN` rejected); returns JWT |
| `POST` | `/api/v1/auth/login` | Public | Returns Bearer JWT |
| `GET` | `/api/v1/auth/me` | Bearer JWT | Returns the authenticated user's summary |

### Restaurants
| Method | Path | Auth | Notes |
| --- | --- | --- | --- |
| `POST` | `/api/v1/restaurants` | `RESTAURANT` | Submits outlet as `PENDING` (enforces 1 outlet per owner) |
| `PUT` | `/api/v1/restaurants/{id}/resubmit` | `RESTAURANT` (owner) | Moves `REJECTED` → `PENDING` with corrected `name` and `address` |
| `GET` | `/api/v1/restaurants/me` | `RESTAURANT` | Lists the owner's outlet(s) |
| `GET` | `/api/v1/restaurants/browse` | `CUSTOMER` | Lists `APPROVED` outlets with `CLOSED` / `SOLD_OUT` / `OPEN` (using `Asia/Kolkata`) and `availableCount` |
| `GET` | `/api/v1/restaurants/{id}/listings` | `CUSTOMER` | Lists a restaurant's menu (future deadline, includes sold-out items) |
| `GET` | `/api/v1/restaurants?status=PENDING` | `ADMIN` | Lists outlets by status (defaults to `PENDING`) |
| `POST` | `/api/v1/restaurants/{id}/approve` | `ADMIN` | `PENDING` → `APPROVED` |
| `POST` | `/api/v1/restaurants/{id}/reject` | `ADMIN` | `PENDING` → `REJECTED` |

### Food Listings
| Method | Path | Auth | Notes |
| --- | --- | --- | --- |
| `POST` | `/api/v1/listings` | `RESTAURANT` (`APPROVED` outlet) | `price >= 0`, `initialQty >= 1`, `pickupDeadline > now()` & `> preparedAt` |
| `GET` | `/api/v1/listings/mine` | `RESTAURANT` | Lists the owner's listings with current `availableQty` and `version` |
| `PUT` | `/api/v1/listings/{id}` | `RESTAURANT` (owner) | Requires `version`; returns `409` if stock/details changed concurrently |
| `GET` | `/api/v1/listings?page=0&size=20` | `CUSTOMER` | Paginated browse: stock `> 0`, future deadline, `APPROVED` restaurant |

### Reservations
| Method | Path | Auth | Notes |
| --- | --- | --- | --- |
| `POST` | `/api/v1/reservations` | `CUSTOMER` | Reads customer from JWT; atomic stock decrement + `unit_price` snapshot; idempotent |
| `GET` | `/api/v1/reservations/mine` | `CUSTOMER` | Lists caller's reservations (including active QR token) |
| `POST` | `/api/v1/reservations/{id}/cancel` | `CUSTOMER` (owner) | `RESERVED` → `CANCELLED` before deadline; restores stock once |
| `POST` | `/api/v1/reservations/verify-pickup` | `RESTAURANT` (owner) | Read-only QR scan preview: item, qty, `unitPrice`, `totalAmount` |
| `POST` | `/api/v1/reservations/confirm-pickup` | `RESTAURANT` (owner) | Marks `COMPLETED` / `PAID` after collecting cash |

### Postman Demo Collection
Import [docs/lastcrumb-v1.postman_collection.json](docs/lastcrumb-v1.postman_collection.json) into Postman (uses variables only — zero real passwords or tokens).

### Dev-Profile Dummy Data Seeder
Runs **only** when `--spring.profiles.active=dev` and `DEV_SEED_PASSWORD` are set (never in Flyway or production):
```powershell
$env:DEV_SEED_PASSWORD = "YOUR_LOCAL_DEMO_PASSWORD"
.\gradlew.bat bootRun --args="--spring.profiles.active=dev"
```
Seeds 10 approved Aurangabad outlets (5 `OPEN`, 3 `SOLD_OUT`, 2 `CLOSED`) with 3–4 items each, skipping duplicates and refreshing hours/deadlines relative to `now` on every restart.

### One-Time Local Admin Bootstrap
Set `ADMIN_EMAIL` and `ADMIN_PASSWORD` for **one** startup, then remove them and log in via `POST /api/v1/auth/login` (public registration always blocks `ADMIN`).

## Planned Next Slices
1. Soft-delete account flow & phone verification
2. Run `ReservationConcurrencyIntegrationTest` in Docker / GitHub Actions CI
