# tdb-parking-backend

Spring Boot backend for pilgrim vehicle parking at the Travancore Devaswom Board.

See [code conventions](CONTRIBUTING.md) for formatting and Spring Boot conventions.
Run `./mvnw spotless:apply` to format Java sources; `./mvnw verify` checks formatting
before running the tests.

## Run the tests

Use JDK 17 and the included Maven wrapper. Run `./mvnw clean verify` from the
repository root. [The API tests](src/test/java/com/tdb/parking_backend/ParkingBackendApplicationTests.java)
use MockMvc, Liquibase and an in-memory H2 database in PostgreSQL mode.
No local credentials or Docker daemon are required. To test against a disposable
PostgreSQL database instead, override `SPRING_DATASOURCE_URL`,
`SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` and
`SPRING_DATASOURCE_DRIVER_CLASS_NAME=org.postgresql.Driver`. Tests insert data.

### Run a subset

| Scope | Command |
| --- | --- |
| Entity and service unit tests, without a database | `./mvnw -Dtest=ParkingWindowTest,ParkingWindowServiceTest,BookingServiceTest test` |
| HTTP endpoints and exception handling | `./mvnw -Dtest=ParkingBackendApplicationTests,GlobalExceptionHandlerTest test` |
| Database constraints and rollback | `./mvnw -Dtest=BookingPersistenceTest test` |
| Concurrent booking (single and dual instance) | `./mvnw -Dtest=ConcurrentBookingIntegrationTest test` |

The [unit tests](src/test/java/com/tdb/parking_backend/service) mock the repositories.
The HTTP tests exercise the actual services and database, including two requests
for the final space. The [rollback test](src/test/java/com/tdb/parking_backend/repository/BookingPersistenceTest.java)
bypasses HTTP validation and supplies an oversized second registration to trigger
a database failure. It checks the original balance and verifies that no booking
or first vehicle remains. Maven writes per-class results to `target/surefire-reports/`.

## Run locally

Use JDK 17 and a running PostgreSQL instance. Ensure the database exists and the
user can connect to it. Set all three variables in your environment or add them
to the Git-ignored `parking-local.properties` file in the project root. Replace
the password placeholder with your local password.

```properties
POSTGRES_URL=jdbc:postgresql://localhost:5432/tdb_parking_db
POSTGRES_USER=tdb_parking_user
POSTGRES_PASSWORD=<your-database-password>
```

The database user needs permission to create tables and indexes. Liquibase applies
the migration on startup and Hibernate validates the mappings.

```sh
./mvnw spring-boot:run
```

Check [application health](http://localhost:8080/actuator/health) once the server starts.

## P1 parking booking API

| Method | Path | Success |
| --- | --- | --- |
| POST | `/api/parking-windows` | 201 with the new window |
| GET | `/api/parking-windows/{id}` | 200 with current availability |
| POST | `/api/bookings` | 201 with the saved booking |
| GET | `/api/bookings/{id}` | 200 with the booking and vehicles |

Successful responses contain the resource in `payload` and the message `SUCCESS`.

### Create a window and book three spaces

Run in Bash with curl and jq. The commands capture generated IDs so they also
work on a nonempty database.

```bash
api=http://localhost:8080/api
window=$(curl -fsS "$api/parking-windows" -H 'Content-Type: application/json' \
  -d '{"groundCode":"NLK","date":"2030-12-25","startTime":"10:00:00","capacity":10}')
echo "$window"
wid=$(jq -r .payload.id <<< "$window")

booking=$(curl -fsS "$api/bookings" -H 'Content-Type: application/json' -d @- <<EOF
{
  "parkingWindowId": $wid,
  "pilgrimName": "Arun Kumar",
  "phoneNumber": "9876543210",
  "vehicleRegistrationNumbers": ["KL01AB1234","KL02CD5678","KL03EF9012"]
}
EOF
)
bid=$(jq -r .payload.id <<< "$booking")
curl -sS "$api/bookings/$bid"
curl -sS "$api/parking-windows/$wid"
```

The window starts with ten available spaces. Both booking endpoints return
the same fields. Example IDs and timestamps vary.

```json
{
  "payload": {
    "id": 1,
    "parkingWindowId": 1,
    "pilgrimName": "Arun Kumar",
    "phoneNumber": "9876543210",
    "vehicleRegistrationNumbers": ["KL01AB1234","KL02CD5678","KL03EF9012"],
    "numberOfSpaces": 3,
    "createdAt": "2030-12-20T09:15:00"
  },
  "message": "SUCCESS"
}
```

The window lookup now returns seven remaining spaces.

```json
{
  "payload": {
    "id": 1,
    "groundCode": "NLK",
    "date": "2030-12-25",
    "startTime": "10:00:00",
    "capacity": 10,
    "remainingSpaces": 7
  },
  "message": "SUCCESS"
}
```

### Check overbooking

```bash
curl -i "$api/bookings" -H 'Content-Type: application/json' -d @- <<EOF
{
  "parkingWindowId": $wid,
  "pilgrimName": "Anu",
  "phoneNumber": "9876543210",
  "vehicleRegistrationNumbers": ["KL01","KL02","KL03","KL04","KL05","KL06","KL07","KL08"]
}
EOF
curl -sS "$api/parking-windows/$wid"
```

Expect HTTP 409 and seven spaces still available.

```json
{"status":409,"error":"INSUFFICIENT_SPACES","message":"Only 7 parking spaces are available."}
```

All API errors use `status`, `error` and `message`. Invalid input returns 400,
missing resources or routes return 404 and insufficient capacity returns 409.
Unsupported methods return 405, incompatible Accept headers return 406 and
unsupported request content types return 415. Unexpected failures return 500
with a generic message and no stack trace.

## Assumptions and design

- Each POST creates a distinct window. The date and time are local to the ground.
  Use YYYY-MM-DD and HH:mm:ss. No future-date or duration rule is assumed.
- Use positive IDs and capacity, a ground code up to 20 characters, a name up to
  100 characters and a phone string of 10–15 digits.
- Each vehicle takes one space. Registrations require at least one letter or digit and allow up to 20 letters, digits,
  spaces or hyphens. Outer whitespace and case are ignored for duplicates within
  a booking. The API rejects unknown fields, including client-supplied counts.
- Controllers accept validated request DTOs. Response DTOs keep JPA
  relationships out of JSON. Services use Spring Data repositories.
- Booking locks the window row until the transaction ends. Requests for that
  window may wait, but different windows can be booked independently.
  The booking cascades inserts to its vehicles. A failed insert rolls back
  the capacity update. The database also checks capacity bounds and enforces
  unique vehicle numbers per booking.
- Cancellation (`POST /api/bookings/{id}/cancel`) marks the booking `CANCELLED`
  instead of deleting it, sets `cancelledAt`, and returns the booking's spaces
  to the window (locking window then booking to avoid deadlocks). Cancellation
  is rejected with `409 WINDOW_ALREADY_STARTED` at or after the window's start
  time (`date` + `startTime`). Cancelling an already-cancelled booking is
  rejected with `409 BOOKING_ALREADY_CANCELLED` so duplicate cancellations are
  explicit to callers and spaces are never restored twice.

### Receipt numbers (P5)

Booking responses include `receiptNumber`, for example `NLK/2026-27/000312`.
The financial year uses the booking creation date in `Asia/Kolkata`, April through
March, independently for each ground. Cancelled bookings retain their receipt;
idempotent retries return the original receipt. Failed transactions consume no number.
Sequences have at least six digits and continue beyond 999999 without truncation.

Allocation lives in `ReceiptSequenceRepository`, using a counter row per ground and
financial year held through booking commit. Database locking also protects concurrent
first use across application instances. Different ground/year pairs allocate independently,
without scanning booking history. Counter changes roll back with failed bookings.
The repository uses Spring Data JPA: JPQL updates and reads the counter, while a native
`INSERT ... ON CONFLICT DO NOTHING` safely creates a counter on first use.
Booking records must be retained for the audit trail. The migration backfills existing bookings in creation
order (ID breaks ties), including cancellations, interpreting historical timestamps
as local dates. Verify the historical database timezone before production migration.

Migration 1.5.0 seeds counters from existing issued numbers without renumbering receipts.
Stop all old application instances before applying this migration and deploying the new
version: the old global-lock allocator cannot run alongside the counter allocator.
