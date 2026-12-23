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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/parking-windows")
@RequiredArgsConstructor
public class ParkingWindowController {
    private final ParkingWindowService parkingWindowService;

    @PostMapping
    public ResponseEntity<Response<ParkingWindowResponse>> create(
            @Valid @RequestBody CreateWindowRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Response.success(parkingWindowService.create(request)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Response<ParkingWindowResponse>> get(@PathVariable @Positive long id) {
        return ResponseEntity.ok(Response.success(parkingWindowService.get(id)));
    }
}
