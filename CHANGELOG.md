All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Changed

- Standardized Java production and test formatting with a pinned Spotless formatter and a Maven validation check.
- Added EditorConfig and contributor conventions for imports, naming, JPA repositories, transactions, and migrations.
- Replaced wildcard imports, clarified receipt identifier and financial-year names, and added explicit repository query parameter bindings without changing API behavior.

## [1.5.0] - 2026-12-23

### Added

- Liquibase migration `changelog-1.5.0.sql` seeds per-ground, per-financial-year receipt counters from existing bookings, including cancellations, without changing issued receipt numbers.
- Tests covering the March–April financial-year boundary in `Asia/Kolkata`, independent counters, concurrent allocations across application instances, rollback, and migration of existing receipts.

### Changed

- Moved receipt database access from `BookingService` into Spring Data JPA `ReceiptSequenceRepository`, using JPQL for counter updates and reads and a native conflict-safe insert for first use.
- Replaced the global receipt lock and booking-history scan with transactional counters per ground and financial year. Concurrent bookings receive unique sequential numbers, and failed bookings consume no receipt number.

### Deployment

- Stop all old application instances before applying migration 1.5.0 and deploying this version; the old receipt allocator cannot run alongside the new counter allocator.

## [1.4.0] - 2026-12-23

### Added

- The board's auditors need a receipt number on every booking.


## [1.3.0] - 2026-12-23

### Added

- P4 booking cancellation endpoint `POST /api/bookings/{id}/cancel` restoring spaces to the window when cancelled before the window starts.
- Booking lifecycle status (`CONFIRMED` / `CANCELLED`) and `cancelledAt` timestamp in `BookingResponse` and Liquibase migration `changelog-1.3.0.sql`.
- `409 BOOKING_ALREADY_CANCELLED` for duplicate cancellations (preserving audit history and preventing double release) and `409 WINDOW_ALREADY_STARTED` once the window start time is reached.
- Injectable `Clock` bean and unit, persistence, concurrent cancellation, and P3-retry-after-cancel tests.

## [1.2.0] - 2026-12-23

### Added

- P3 safe retries via optional `Idempotency-Key` header on `POST /api/bookings` returning the original booking on matching retries (including when the window is full).
- Request SHA-256 fingerprinting (`request_hash`) and `409 IDEMPOTENCY_KEY_REUSED` / `400 INVALID_IDEMPOTENCY_KEY` error handling.
- Liquibase migration `changelog-1.2.0.sql` adding `idempotency_key`, `request_hash`, uniqueness, and pair check constraints to `bookings`.
- Unit, persistence, and integration tests covering sequential, normalized, mismatched, invalid, concurrent same-window, and concurrent cross-window retries.

## [1.1.1] - 2026-12-23

### Added

- P2 integration tests verifying 50 simultaneous booking requests against a capacity-10 window across both a single instance and two instances sharing the same database.
- README entry documenting how to run `ConcurrentBookingIntegrationTest`.

## [1.1.0] - 2026-12-23

### Added

- P1 parking APIs to create and retrieve parking windows and multi-vehicle bookings.
- Transactional reservations that prevent overbooking and preserve availability when a booking fails.
- Liquibase migrations for parking windows, bookings and vehicles.
- Request validation, consistent JSON responses and centralized error handling.
- Automated tests for capacity limits, concurrent bookings, transaction rollback and API errors.

### Changed

- Set the Maven compiler target to Java 17.

## [1.0.0] - 2026-12-23
- Initial commit
