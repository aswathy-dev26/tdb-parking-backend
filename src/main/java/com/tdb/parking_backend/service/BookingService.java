package com.tdb.parking_backend.service;

import com.tdb.parking_backend.dto.BookingResponse;
import com.tdb.parking_backend.dto.CreateBookingRequest;
import com.tdb.parking_backend.entity.Booking;
import com.tdb.parking_backend.exception.ApiException;
import com.tdb.parking_backend.exception.ErrorCode;
import com.tdb.parking_backend.repository.BookingRepository;
import com.tdb.parking_backend.repository.ParkingWindowRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class BookingService {
    private final ParkingWindowRepository parkingWindowRepository;
    private final BookingRepository bookingRepository;

    @Transactional
    public BookingResponse create(CreateBookingRequest request) {
        var numbers = new LinkedHashSet<String>();
        for (String number : request.getVehicleRegistrationNumbers()) {
            if (!numbers.add(number.strip().toUpperCase(Locale.ROOT))) {
                throw new ApiException(ErrorCode.DUPLICATE_VEHICLE);
            }
        }

        // Hold the window lock until both the capacity change and vehicle inserts commit.
        var window = parkingWindowRepository.findForBooking(request.getParkingWindowId())
                .orElseThrow(() -> new ApiException(ErrorCode.WINDOW_NOT_FOUND));
        if (!window.reserve(numbers.size())) {
            throw new ApiException(ErrorCode.INSUFFICIENT_SPACES, window.getRemainingSpaces());
        }
        var booking = new Booking(window, request.getPilgrimName().strip(), request.getPhoneNumber(), numbers);
        return BookingResponse.from(bookingRepository.save(booking));
    }

    @Transactional(readOnly = true)
    public BookingResponse get(long id) {
        return bookingRepository.findById(id).map(BookingResponse::from)
                .orElseThrow(() -> new ApiException(ErrorCode.BOOKING_NOT_FOUND));
    }
}
