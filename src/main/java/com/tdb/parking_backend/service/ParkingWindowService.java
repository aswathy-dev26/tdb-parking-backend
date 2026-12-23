package com.tdb.parking_backend.service;

import com.tdb.parking_backend.dto.CreateWindowRequest;
import com.tdb.parking_backend.dto.ParkingWindowResponse;
import com.tdb.parking_backend.entity.ParkingWindow;
import com.tdb.parking_backend.exception.ApiException;
import com.tdb.parking_backend.exception.ErrorCode;
import com.tdb.parking_backend.repository.ParkingWindowRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ParkingWindowService {
    private final ParkingWindowRepository parkingWindowRepository;

    public ParkingWindowResponse create(CreateWindowRequest request) {
        var window =
                new ParkingWindow(
                        request.getGroundCode().strip(),
                        request.getDate(),
                        request.getStartTime(),
                        request.getCapacity());
        return ParkingWindowResponse.from(parkingWindowRepository.save(window));
    }

    public ParkingWindowResponse get(long id) {
        return parkingWindowRepository
                .findById(id)
                .map(ParkingWindowResponse::from)
                .orElseThrow(() -> new ApiException(ErrorCode.WINDOW_NOT_FOUND));
    }
}
