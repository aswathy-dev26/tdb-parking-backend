package com.tdb.parking_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.tdb.parking_backend.dto.CreateWindowRequest;
import com.tdb.parking_backend.entity.ParkingWindow;
import com.tdb.parking_backend.exception.ApiException;
import com.tdb.parking_backend.exception.ErrorCode;
import com.tdb.parking_backend.repository.ParkingWindowRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ParkingWindowServiceTest {
    private static final LocalDate DATE = LocalDate.of(2032, 2, 29);

    @Mock private ParkingWindowRepository parkingWindowRepository;
    @InjectMocks private ParkingWindowService parkingWindowService;

    @Test
    void creationTrimsGroundCodeAndInitializesAvailability() {
        when(parkingWindowRepository.save(any(ParkingWindow.class))).thenAnswer(returnsFirstArg());
        var request = new CreateWindowRequest("  NLK ", DATE, LocalTime.MIDNIGHT, 10);

        var result = parkingWindowService.create(request);

        assertThat(result.getGroundCode()).isEqualTo("NLK");
        assertThat(result.getCapacity()).isEqualTo(10);
        assertThat(result.getRemainingSpaces()).isEqualTo(10);
        assertThat(result.getDate()).isEqualTo(DATE);
        assertThat(result.getStartTime()).isEqualTo(LocalTime.MIDNIGHT);
    }

    @Test
    void lookupReturnsCurrentAvailability() {
        var window = new ParkingWindow("NLK", DATE, LocalTime.NOON, 10);
        window.reserve(3);
        when(parkingWindowRepository.findById(42L)).thenReturn(Optional.of(window));

        assertThat(parkingWindowService.get(42L).getRemainingSpaces()).isEqualTo(7);
    }

    @Test
    void missingWindowHasDedicatedError() {
        when(parkingWindowRepository.findById(42L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> parkingWindowService.get(42L))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.WINDOW_NOT_FOUND));
    }
}
