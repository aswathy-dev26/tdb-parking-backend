package com.tdb.parking_backend.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tdb.parking_backend.dto.CreateBookingRequest;
import com.tdb.parking_backend.entity.ParkingWindow;
import com.tdb.parking_backend.service.BookingService;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class BookingPersistenceTest {
    private final ParkingWindowRepository parkingWindowRepository;
    private final BookingService bookingService;
    private final JdbcTemplate jdbc;

    @Autowired
    BookingPersistenceTest(
            ParkingWindowRepository parkingWindowRepository,
            BookingService bookingService,
            JdbcTemplate jdbc) {
        this.parkingWindowRepository = parkingWindowRepository;
        this.bookingService = bookingService;
        this.jdbc = jdbc;
    }

    private long createWindow() {
        return parkingWindowRepository
                .save(new ParkingWindow("NLK", LocalDate.of(2030, 12, 25), LocalTime.NOON, 3))
                .getId();
    }

    @Test
    void secondVehicleFailureRollsBackEntireBooking() {
        // No test transaction here. Read back committed state after the service transaction ends.
        long id = createWindow();
        String first = UUID.randomUUID().toString().substring(0, 18);
        // Bypass HTTP validation to exercise the database VARCHAR(20) limit after one valid insert.
        var request =
                new CreateBookingRequest(id, "Arun", "0123456789", List.of(first, "X".repeat(21)));

        assertThatThrownBy(() -> bookingService.create(request))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(parkingWindowRepository.findById(id).orElseThrow().getRemainingSpaces())
                .isEqualTo(3);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM bookings WHERE parking_window_id = ?",
                                Long.class,
                                id))
                .isZero();
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM booking_vehicles WHERE vehicle_number = ?",
                                Long.class,
                                first))
                .isZero();
    }

    @Transactional
    @ParameterizedTest
    @CsvSource({"0,0", "-1,0", "3,-1", "3,4"})
    void schemaRejectsInvalidCapacityOrBalance(int capacity, int remaining) {
        String sql =
                """
                INSERT INTO parking_windows (ground_code, parking_date, start_time, capacity, remaining_spaces)
                VALUES ('NLK', CURRENT_DATE, TIME '10:00:00', ?, ?)
                """;
        assertThatThrownBy(() -> jdbc.update(sql, capacity, remaining))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional
    void schemaRejectsDuplicateVehicleWithinBooking() {
        var request =
                new CreateBookingRequest(createWindow(), "Arun", "0123456789", List.of("KL01"));
        long id = bookingService.create(request).getId();
        assertThatThrownBy(
                        () ->
                                jdbc.update(
                                        "INSERT INTO booking_vehicles (booking_id, vehicle_number) VALUES (?, 'KL01')",
                                        id))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional
    void schemaRejectsVehicleWithoutBooking() {
        assertThatThrownBy(
                        () ->
                                jdbc.update(
                                        "INSERT INTO booking_vehicles (booking_id, vehicle_number) VALUES (?, 'KL01')",
                                        Long.MAX_VALUE))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional
    void schemaRejectsBookingWithoutWindow() {
        String sql =
                """
                INSERT INTO bookings (parking_window_id, pilgrim_name, phone_number, number_of_spaces)
                VALUES (?, 'Arun', '0123456789', 1)
                """;
        assertThatThrownBy(() -> jdbc.update(sql, Long.MAX_VALUE))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional
    void schemaRejectsZeroSpaces() {
        long id = createWindow();
        String sql =
                """
                INSERT INTO bookings (parking_window_id, pilgrim_name, phone_number, number_of_spaces)
                VALUES (?, 'Arun', '0123456789', 0)
                """;
        assertThatThrownBy(() -> jdbc.update(sql, id))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional
    void schemaRejectsDuplicateIdempotencyKey() {
        long id = createWindow();
        String key = "idem-" + UUID.randomUUID();
        String hash = "a".repeat(64);
        String sql =
                """
                INSERT INTO bookings (parking_window_id, pilgrim_name, phone_number, number_of_spaces, receipt_number, receipt_year, receipt_sequence,
                                      idempotency_key, request_hash)
                VALUES (?, 'Arun', '0123456789', 1, CAST(RANDOM_UUID() AS VARCHAR), 2026, 1, ?, ?)
                """;
        jdbc.update(sql, id, key, hash);
        assertThatThrownBy(() -> jdbc.update(sql, id, key, hash))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional
    void schemaAllowsMultipleBookingsWithoutIdempotencyKey() {
        long id = createWindow();
        String sql =
                """
                INSERT INTO bookings (parking_window_id, pilgrim_name, phone_number, number_of_spaces, receipt_number, receipt_year, receipt_sequence)
                VALUES (?, 'Arun', '0123456789', 1, CAST(RANDOM_UUID() AS VARCHAR), 2026, 1)
                """;
        jdbc.update(sql, id);
        jdbc.update(sql, id);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM bookings WHERE parking_window_id = ?",
                                Long.class,
                                id))
                .isEqualTo(2);
    }

    @Test
    @Transactional
    void schemaRejectsPartialIdempotencyColumns() {
        long id = createWindow();
        String sql =
                """
                INSERT INTO bookings (parking_window_id, pilgrim_name, phone_number, number_of_spaces,
                                      idempotency_key, request_hash)
                VALUES (?, 'Arun', '0123456789', 1, ?, ?)
                """;
        assertThatThrownBy(() -> jdbc.update(sql, id, "key-without-hash", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(sql, id, null, "b".repeat(64)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional
    void schemaRejectsInvalidBookingStatus() {
        long id = createWindow();
        String sql =
                """
                INSERT INTO bookings (parking_window_id, pilgrim_name, phone_number, number_of_spaces, status)
                VALUES (?, 'Arun', '0123456789', 1, 'PENDING')
                """;
        assertThatThrownBy(() -> jdbc.update(sql, id))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional
    void schemaRejectsInconsistentCancellationColumns() {
        long id = createWindow();
        String sql =
                """
                INSERT INTO bookings (parking_window_id, pilgrim_name, phone_number, number_of_spaces,
                                      status, cancelled_at)
                VALUES (?, 'Arun', '0123456789', 1, ?, ?)
                """;
        assertThatThrownBy(() -> jdbc.update(sql, id, "CONFIRMED", java.time.LocalDateTime.now()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(sql, id, "CANCELLED", null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
