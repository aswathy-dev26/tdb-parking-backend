package com.tdb.parking_backend.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ParkingWindowTest {
    private final ParkingWindow window =
            new ParkingWindow("NLK", LocalDate.of(2030, 12, 25), LocalTime.NOON, 10);

    @Test
    void newWindowStartsAtFullCapacity() {
        assertThat(window.getRemainingSpaces()).isEqualTo(window.getCapacity()).isEqualTo(10);
        assertThat(window.getBookings()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 3, 9, 10})
    void reservesExactlyTheRequestedSpaces(int spaces) {
        assertThat(window.reserve(spaces)).isTrue();
        assertThat(window.getRemainingSpaces()).isEqualTo(10 - spaces);
        assertThat(window.getCapacity()).isEqualTo(10);
    }

    @ParameterizedTest
    @ValueSource(ints = {Integer.MIN_VALUE, -1, 0, 8, Integer.MAX_VALUE})
    void invalidReservationPreservesPreviousBalance(int spaces) {
        assertThat(window.reserve(3)).isTrue();
        assertThat(window.reserve(spaces)).isFalse();
        assertThat(window.getRemainingSpaces()).isEqualTo(7);
    }

    @Test
    void soldOutWindowRejectsFurtherReservations() {
        assertThat(window.reserve(3)).isTrue();
        assertThat(window.reserve(7)).isTrue();
        assertThat(window.reserve(1)).isFalse();
        assertThat(window.getRemainingSpaces()).isZero();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 3, 7})
    void releasesSpacesUpToCapacity(int spaces) {
        assertThat(window.reserve(7)).isTrue();
        assertThat(window.release(spaces)).isTrue();
        assertThat(window.getRemainingSpaces()).isEqualTo(3 + spaces);
    }

    @ParameterizedTest
    @ValueSource(ints = {Integer.MIN_VALUE, -1, 0, 4, Integer.MAX_VALUE})
    void invalidReleasePreservesPreviousBalance(int spaces) {
        assertThat(window.reserve(3)).isTrue();
        assertThat(window.release(spaces)).isFalse();
        assertThat(window.getRemainingSpaces()).isEqualTo(7);
    }

    @Test
    void hasStartedAtOrAfterWindowStartOnly() {
        LocalDateTime start = LocalDateTime.of(2030, 12, 25, 12, 0, 0);
        assertThat(window.hasStarted(start.minusSeconds(1))).isFalse();
        assertThat(window.hasStarted(start)).isTrue();
        assertThat(window.hasStarted(start.plusSeconds(1))).isTrue();
    }
}
