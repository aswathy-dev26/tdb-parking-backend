package com.tdb.parking_backend.controller;

import com.tdb.parking_backend.dto.BookingResponse;
import com.tdb.parking_backend.dto.CreateBookingRequest;
import com.tdb.parking_backend.response.Response;
import com.tdb.parking_backend.service.BookingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/bookings")
@RequiredArgsConstructor
public class BookingController {
    private final BookingService bookingService;

    @PostMapping
    public ResponseEntity<Response<BookingResponse>> create(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateBookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Response.success(bookingService.create(request, idempotencyKey)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Response<BookingResponse>> get(@PathVariable @Positive long id) {
        return ResponseEntity.ok(Response.success(bookingService.get(id)));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<Response<BookingResponse>> cancel(@PathVariable @Positive long id) {
        return ResponseEntity.ok(Response.success(bookingService.cancel(id)));
    }
}
