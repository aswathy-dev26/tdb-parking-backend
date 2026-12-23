package com.tdb.parking_backend.controller;

import com.tdb.parking_backend.dto.CreateWindowRequest;
import com.tdb.parking_backend.dto.ParkingWindowResponse;
import com.tdb.parking_backend.response.Response;
import com.tdb.parking_backend.service.ParkingWindowService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/parking-windows")
@RequiredArgsConstructor
public class ParkingWindowController {
    private final ParkingWindowService service;

    @PostMapping
    public ResponseEntity<Response<ParkingWindowResponse>> create(@Valid @RequestBody CreateWindowRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Response.success(service.create(request)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Response<ParkingWindowResponse>> get(@PathVariable @Positive long id) {
        return ResponseEntity.ok(Response.success(service.get(id)));
    }
}
