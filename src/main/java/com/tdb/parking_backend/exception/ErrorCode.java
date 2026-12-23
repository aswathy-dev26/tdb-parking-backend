package com.tdb.parking_backend.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Invalid request."),
    INVALID_ID(HttpStatus.BAD_REQUEST, "ID must be a positive integer."),
    UNKNOWN_FIELD(HttpStatus.BAD_REQUEST, "Unexpected field: %s"),
    INVALID_REQUEST(
            HttpStatus.BAD_REQUEST,
            "Check JSON syntax and field types. Use yyyy-MM-dd for date and HH:mm:ss for startTime."),
    DUPLICATE_VEHICLE(HttpStatus.BAD_REQUEST, "Vehicle numbers must be distinct."),
    INVALID_IDEMPOTENCY_KEY(
            HttpStatus.BAD_REQUEST,
            "Idempotency-Key must be 1 to 100 printable ASCII characters with no spaces."),
    WINDOW_NOT_FOUND(HttpStatus.NOT_FOUND, "Parking window not found."),
    BOOKING_NOT_FOUND(HttpStatus.NOT_FOUND, "Booking not found."),
    ENDPOINT_NOT_FOUND(HttpStatus.NOT_FOUND, "Endpoint not found."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed for this endpoint."),
    NOT_ACCEPTABLE(HttpStatus.NOT_ACCEPTABLE, "Request application/json in the Accept header."),
    INSUFFICIENT_SPACES(HttpStatus.CONFLICT, "Only %d parking spaces are available."),
    IDEMPOTENCY_KEY_REUSED(
            HttpStatus.CONFLICT,
            "Idempotency-Key has already been used with a different booking request."),
    BOOKING_ALREADY_CANCELLED(HttpStatus.CONFLICT, "Booking is already cancelled."),
    WINDOW_ALREADY_STARTED(
            HttpStatus.CONFLICT,
            "Booking cannot be cancelled after the parking window has started."),
    UNSUPPORTED_MEDIA_TYPE(
            HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Use Content-Type: application/json."),
    REQUEST_ERROR(HttpStatus.BAD_REQUEST, "Invalid request."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.");

    public static final String PHONE_FORMAT = "must contain 10 to 15 digits";
    public static final String VEHICLE_FORMAT =
            "must contain letters or digits and may include spaces and hyphens";

    private final HttpStatus status;
    private final String message;

    public static ErrorCode forRequestStatus(int status) {
        return switch (status) {
            case 404 -> ENDPOINT_NOT_FOUND;
            case 405 -> METHOD_NOT_ALLOWED;
            case 406 -> NOT_ACCEPTABLE;
            case 415 -> UNSUPPORTED_MEDIA_TYPE;
            default -> REQUEST_ERROR;
        };
    }
}
