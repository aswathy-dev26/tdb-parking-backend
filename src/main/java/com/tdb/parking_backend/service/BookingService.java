package com.tdb.parking_backend.service;

import com.tdb.parking_backend.dto.BookingResponse;
import com.tdb.parking_backend.dto.CreateBookingRequest;
import com.tdb.parking_backend.entity.Booking;
import com.tdb.parking_backend.entity.BookingStatus;
import com.tdb.parking_backend.exception.ApiException;
import com.tdb.parking_backend.exception.ErrorCode;
import com.tdb.parking_backend.repository.BookingRepository;
import com.tdb.parking_backend.repository.ParkingWindowRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class BookingService {
    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 100;
    private static final Pattern IDEMPOTENCY_KEY_PATTERN = Pattern.compile("[\\x21-\\x7E]+");

    private final ParkingWindowRepository parkingWindowRepository;
    private final BookingRepository bookingRepository;
    private final Clock clock;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Transactional
    public BookingResponse create(CreateBookingRequest request) {
        return create(request, null);
    }

    @Transactional
    public BookingResponse create(CreateBookingRequest request, String idempotencyKey) {
        String normalizedKey = normalizeIdempotencyKey(idempotencyKey);
        var numbers = new LinkedHashSet<String>();
        for (String number : request.getVehicleRegistrationNumbers()) {
            if (!numbers.add(number.strip().toUpperCase(Locale.ROOT))) {
                throw new ApiException(ErrorCode.DUPLICATE_VEHICLE);
            }
        }
        String pilgrimName = request.getPilgrimName().strip();
        String requestHash = normalizedKey == null ? null
                : hashRequest(request.getParkingWindowId(), pilgrimName, request.getPhoneNumber(), numbers);

        // Fast path: return an already-committed booking without taking a window row lock.
        if (normalizedKey != null) {
            var existing = findExisting(normalizedKey, requestHash);
            if (existing != null) {
                return existing;
            }
        }

        // Hold the window lock until both the capacity change and vehicle inserts commit.
        var window = parkingWindowRepository.findForBooking(request.getParkingWindowId())
                .orElseThrow(() -> new ApiException(ErrorCode.WINDOW_NOT_FOUND));

        // Re-check under the window lock in case an identical retry committed while waiting.
        if (normalizedKey != null) {
            var existing = findExisting(normalizedKey, requestHash);
            if (existing != null) {
                return existing;
            }
        }

        if (!window.reserve(numbers.size())) {
            throw new ApiException(ErrorCode.INSUFFICIENT_SPACES, window.getRemainingSpaces());
        }
        var booking = new Booking(window, pilgrimName, request.getPhoneNumber(), numbers, normalizedKey, requestHash);
        // This update holds a database row lock until the booking and its vehicles commit.
        jdbc.update("UPDATE receipt_allocation_lock SET revision = revision WHERE id = 1");
        var today = java.time.LocalDate.now(clock.withZone(java.time.ZoneId.of("Asia/Kolkata")));
        int year = today.getYear() - (today.getMonthValue() < 4 ? 1 : 0);
        Long sequence = jdbc.queryForObject("""
                SELECT COALESCE(MAX(b.receipt_sequence), 0) + 1 FROM bookings b
                JOIN parking_windows w ON w.id = b.parking_window_id
                WHERE w.ground_code = ? AND b.receipt_year = ?
                """, Long.class, window.getGroundCode(), year);
        booking.assignReceipt(year, sequence);
        return BookingResponse.from(bookingRepository.save(booking));
    }

    private BookingResponse findExisting(String idempotencyKey, String requestHash) {
        var existing = bookingRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isEmpty()) {
            return null;
        }
        var booking = existing.get();
        if (!requestHash.equals(booking.getRequestHash())) {
            throw new ApiException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
        }
        return BookingResponse.from(booking);
    }

    private static String normalizeIdempotencyKey(String raw) {
        if (raw == null) {
            return null;
        }
        String key = raw.strip();
        if (key.isEmpty() || key.length() > MAX_IDEMPOTENCY_KEY_LENGTH || !IDEMPOTENCY_KEY_PATTERN.matcher(key).matches()) {
            throw new ApiException(ErrorCode.INVALID_IDEMPOTENCY_KEY);
        }
        return key;
    }

    private static String hashRequest(Long windowId, String pilgrimName, String phoneNumber, Set<String> vehicles) {
        StringBuilder canonical = new StringBuilder();
        canonical.append("window=").append(windowId).append('\n');
        canonical.append("name=").append(pilgrimName.length()).append(':').append(pilgrimName).append('\n');
        canonical.append("phone=").append(phoneNumber.length()).append(':').append(phoneNumber).append('\n');
        canonical.append("vehicles=").append(vehicles.size()).append('\n');
        for (String vehicle : vehicles) {
            canonical.append(vehicle.length()).append(':').append(vehicle).append('\n');
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    @Transactional(readOnly = true)
    public BookingResponse get(long id) {
        return bookingRepository.findById(id).map(BookingResponse::from)
                .orElseThrow(() -> new ApiException(ErrorCode.BOOKING_NOT_FOUND));
    }

    @Transactional
    public BookingResponse cancel(long id) {
        // Read windowId without locking bookings first so lock order matches create(): window -> booking.
        Long windowId = bookingRepository.findWindowIdById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.BOOKING_NOT_FOUND));
        var window = parkingWindowRepository.findForBooking(windowId)
                .orElseThrow(() -> new ApiException(ErrorCode.WINDOW_NOT_FOUND));
        var booking = bookingRepository.findForCancellation(id)
                .orElseThrow(() -> new ApiException(ErrorCode.BOOKING_NOT_FOUND));

        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new ApiException(ErrorCode.BOOKING_ALREADY_CANCELLED);
        }
        LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
        if (window.hasStarted(now)) {
            throw new ApiException(ErrorCode.WINDOW_ALREADY_STARTED);
        }
        booking.cancel(now);
        if (!window.release(booking.getNumberOfSpaces())) {
            throw new IllegalStateException("Cannot release spaces beyond window capacity.");
        }
        return BookingResponse.from(booking);
    }
}
