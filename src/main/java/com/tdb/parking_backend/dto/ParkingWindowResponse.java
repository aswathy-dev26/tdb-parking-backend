package com.tdb.parking_backend.dto;

import com.tdb.parking_backend.entity.ParkingWindow;
import java.time.LocalDate;
import java.time.LocalTime;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public final class ParkingWindowResponse {
    private final Long id;
    private final String groundCode;
    private final LocalDate date;
    private final LocalTime startTime;
    private final int capacity;
    private final int remainingSpaces;

    public static ParkingWindowResponse from(ParkingWindow window) {
        return new ParkingWindowResponse(
                window.getId(),
                window.getGroundCode(),
                window.getDate(),
                window.getStartTime(),
                window.getCapacity(),
                window.getRemainingSpaces());
    }
}
