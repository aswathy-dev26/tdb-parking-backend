package com.tdb.parking_backend.exception;

import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import java.util.Locale;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final String IDEMPOTENCY_CONSTRAINT = "uq_bookings_idempotency_key";

    @Getter
    @AllArgsConstructor
    static final class ApiError {
        private final int status;
        private final ErrorCode error;
        private final String message;
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiError> domain(ApiException ex) {
        return response(ex.getErrorCode(), ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> validation(MethodArgumentNotValidException ex) {
        var field = ex.getBindingResult().getFieldError();
        String message =
                field == null
                        ? ErrorCode.VALIDATION_ERROR.getMessage()
                        : field.getField() + " " + field.getDefaultMessage();
        return response(ErrorCode.VALIDATION_ERROR, message);
    }

    @ExceptionHandler({
        HandlerMethodValidationException.class,
        MethodArgumentTypeMismatchException.class
    })
    ResponseEntity<ApiError> invalidId() {
        return response(ErrorCode.INVALID_ID);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> invalidBody(HttpMessageNotReadableException ex) {
        if (ex.getCause() instanceof UnrecognizedPropertyException unknown) {
            return response(
                    ErrorCode.UNKNOWN_FIELD,
                    ErrorCode.UNKNOWN_FIELD.getMessage().formatted(unknown.getPropertyName()));
        }
        return response(ErrorCode.INVALID_REQUEST);
    }

    private ResponseEntity<ApiError> requestError(ErrorResponse ex) {
        int status = ex.getStatusCode().value();
        var code = ErrorCode.forRequestStatus(status);
        return ResponseEntity.status(status)
                .headers(ex.getHeaders())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ApiError(status, code, code.getMessage()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> integrityViolation(DataIntegrityViolationException ex) {
        Throwable cause = ex;
        while (cause != null) {
            if (cause instanceof ConstraintViolationException violation) {
                String constraint = violation.getConstraintName();
                if (constraint != null
                        && constraint.toLowerCase(Locale.ROOT).contains(IDEMPOTENCY_CONSTRAINT)) {
                    return response(ErrorCode.IDEMPOTENCY_KEY_REUSED);
                }
            }
            cause = cause.getCause();
        }
        log.error("Database integrity violation", ex);
        return response(ErrorCode.INTERNAL_ERROR);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception ex) {
        if (ex instanceof ErrorResponse framework && framework.getStatusCode().is4xxClientError()) {
            return requestError(framework);
        }
        log.error("Request failed", ex);
        return response(ErrorCode.INTERNAL_ERROR);
    }

    private ResponseEntity<ApiError> response(ErrorCode code) {
        return response(code, code.getMessage());
    }

    private ResponseEntity<ApiError> response(ErrorCode code, String message) {
        return ResponseEntity.status(code.getStatus())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ApiError(code.getStatus().value(), code, message));
    }
}
