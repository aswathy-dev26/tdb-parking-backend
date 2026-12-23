package com.tdb.parking_backend.dto;

import com.tdb.parking_backend.entity.Booking;
import com.tdb.parking_backend.entity.BookingStatus;
import com.tdb.parking_backend.entity.BookingVehicle;
import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public final class BookingResponse {
    private final Long id;
    private final String receiptNumber;
    private final Long parkingWindowId;
    private final String pilgrimName;
    private final String phoneNumber;
    private final List<String> vehicleRegistrationNumbers;
    private final int numberOfSpaces;
    private final BookingStatus status;
    private final LocalDateTime cancelledAt;
    private final LocalDateTime createdAt;

    public static BookingResponse from(Booking booking) {
        return new BookingResponse(
                booking.getId(),
                booking.getReceiptNumber(),
                booking.getParkingWindow().getId(),
                booking.getPilgrimName(),
                booking.getPhoneNumber(),
                booking.getVehicles().stream().map(BookingVehicle::getVehicleNumber).toList(),
                booking.getNumberOfSpaces(),
                booking.getStatus(),
                booking.getCancelledAt(),
                booking.getCreatedAt());
    }
}
