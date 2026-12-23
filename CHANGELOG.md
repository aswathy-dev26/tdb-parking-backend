All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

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
