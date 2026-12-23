package com.tdb.parking_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.tdb.parking_backend.dto.CreateBookingRequest;
import com.tdb.parking_backend.entity.Booking;
import com.tdb.parking_backend.entity.BookingStatus;
import com.tdb.parking_backend.entity.ParkingWindow;
import com.tdb.parking_backend.exception.ApiException;
import com.tdb.parking_backend.exception.ErrorCode;
import com.tdb.parking_backend.repository.BookingRepository;
import com.tdb.parking_backend.repository.ParkingWindowRepository;
import com.tdb.parking_backend.repository.ReceiptSequenceRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {
    private static final LocalDateTime BEFORE_START = LocalDateTime.of(2030, 12, 25, 11, 59, 59);
    private static final LocalDateTime AT_START = LocalDateTime.of(2030, 12, 25, 12, 0, 0);

    @Mock private ParkingWindowRepository parkingWindowRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private ReceiptSequenceRepository receipts;
    private BookingService bookingService;

    private final ParkingWindow window =
            new ParkingWindow("NLK", LocalDate.of(2030, 12, 25), LocalTime.NOON, 3);

    @BeforeEach
    void setUp() {
        bookingService =
                new BookingService(
                        parkingWindowRepository,
                        bookingRepository,
                        fixedClock(BEFORE_START),
                        receipts);
        lenient().when(receipts.nextSequence(anyString(), anyInt())).thenReturn(1L);
    }

    @ParameterizedTest
    @CsvSource({"2027-03-31T18:29:59Z,2026-27", "2027-03-31T18:30:00Z,2027-28"})
    void receiptsFollowIndianFinancialYear(String instant, String year) {
        var service =
                new BookingService(
                        parkingWindowRepository,
                        bookingRepository,
                        Clock.fixed(Instant.parse(instant), ZoneOffset.UTC),
                        receipts);
        when(parkingWindowRepository.findForBooking(42L)).thenReturn(Optional.of(window));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(returnsFirstArg());
        assertThat(service.create(request("KL01")).getReceiptNumber())
                .isEqualTo("NLK/" + year + "/000001");
    }

    private static Clock fixedClock(LocalDateTime time) {
        return Clock.fixed(time.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
    }

    private CreateBookingRequest request(String... vehicles) {
        return new CreateBookingRequest(42L, " Arun Kumar ", "0123456789", List.of(vehicles));
    }

    @Test
    void savesNormalizedVehiclesInRequestOrderAndLinksTheirBooking() {
        when(parkingWindowRepository.findForBooking(42L)).thenReturn(Optional.of(window));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(returnsFirstArg());

        var result = bookingService.create(request(" kl02 ", "KL01", "kl03"));

        assertThat(result.getVehicleRegistrationNumbers()).containsExactly("KL02", "KL01", "KL03");
        assertThat(result.getNumberOfSpaces()).isEqualTo(3);
        assertThat(result.getPilgrimName()).isEqualTo("Arun Kumar");
        assertThat(result.getPhoneNumber()).isEqualTo("0123456789");
        assertThat(window.getRemainingSpaces()).isZero();
        var captor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(captor.capture());
        var saved = captor.getValue();
        assertThat(saved.getParkingWindow()).isSameAs(window);
        assertThat(saved.getVehicles())
                .hasSize(3)
                .allSatisfy(vehicle -> assertThat(vehicle.getBooking()).isSameAs(saved));
    }

    @ParameterizedTest
    @ValueSource(strings = {"KL01", "kl01", " KL01 ", " kL01 "})
    void duplicateRejectedBeforeLockOrInsert(String duplicate) {
        var input = request("KL01", duplicate);
        assertThatThrownBy(() -> bookingService.create(input))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_VEHICLE));
        verifyNoInteractions(parkingWindowRepository, bookingRepository);
    }

    @Test
    void missingWindowDoesNotCreateBooking() {
        when(parkingWindowRepository.findForBooking(42L)).thenReturn(Optional.empty());
        var input = request("KL01");
        assertThatThrownBy(() -> bookingService.create(input))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.WINDOW_NOT_FOUND));
        verifyNoInteractions(bookingRepository);
    }

    @Test
    void rejectedBookingUsesRemainingSpacesAndDoesNotSave() {
        window.reserve(2);
        when(parkingWindowRepository.findForBooking(42L)).thenReturn(Optional.of(window));
        var input = request("KL01", "KL02");
        assertThatThrownBy(() -> bookingService.create(input))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        ex ->
                                assertThat(ex.getErrorCode())
                                        .isEqualTo(ErrorCode.INSUFFICIENT_SPACES));
        assertThat(window.getRemainingSpaces()).isOne();
        verifyNoInteractions(bookingRepository);
    }

    @Test
    void lookupMapsStoredVehiclesWithoutReservingAgain() {
        var booking = new Booking(window, "Arun", "0123456789", Set.of("KL01"));
        when(bookingRepository.findById(99L)).thenReturn(Optional.of(booking));

        var response = bookingService.get(99L);

        assertThat(response.getVehicleRegistrationNumbers()).containsExactly("KL01");
        assertThat(response.getNumberOfSpaces()).isOne();
        verifyNoInteractions(parkingWindowRepository);
    }

    @Test
    void missingBookingHasDedicatedError() {
        when(bookingRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> bookingService.get(99L))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.BOOKING_NOT_FOUND));
    }

    @Test
    void sameIdempotencyKeyReturnsExistingBookingWithoutLockOrSave() {
        when(parkingWindowRepository.findForBooking(42L)).thenReturn(Optional.of(window));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(returnsFirstArg());
        var firstRequest = request(" kl01 ");
        bookingService.create(firstRequest, "gate-1-seq-1");
        var savedCaptor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(savedCaptor.capture());
        var stored = savedCaptor.getValue();

        reset(parkingWindowRepository, bookingRepository);
        when(bookingRepository.findByIdempotencyKey("gate-1-seq-1"))
                .thenReturn(Optional.of(stored));

        var retried = bookingService.create(request("KL01"), " gate-1-seq-1 ");

        assertThat(retried.getVehicleRegistrationNumbers()).containsExactly("KL01");
        assertThat(retried.getNumberOfSpaces()).isOne();
        assertThat(window.getRemainingSpaces()).isEqualTo(2);
        verifyNoInteractions(parkingWindowRepository);
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void sameIdempotencyKeyFoundAfterLockReturnsExistingWithoutReservingAgain() {
        when(parkingWindowRepository.findForBooking(42L)).thenReturn(Optional.of(window));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(returnsFirstArg());
        bookingService.create(request("KL01"), "gate-1-race");
        var savedCaptor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(savedCaptor.capture());
        var stored = savedCaptor.getValue();

        reset(parkingWindowRepository, bookingRepository);
        when(bookingRepository.findByIdempotencyKey("gate-1-race"))
                .thenReturn(Optional.empty(), Optional.of(stored));
        when(parkingWindowRepository.findForBooking(42L)).thenReturn(Optional.of(window));

        var retried = bookingService.create(request("KL01"), "gate-1-race");

        assertThat(retried.getVehicleRegistrationNumbers()).containsExactly("KL01");
        assertThat(window.getRemainingSpaces()).isEqualTo(2);
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void reusedIdempotencyKeyWithDifferentPayloadIsRejected() {
        when(parkingWindowRepository.findForBooking(42L)).thenReturn(Optional.of(window));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(returnsFirstArg());
        bookingService.create(request("KL01"), "gate-1-seq-2");
        var savedCaptor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(savedCaptor.capture());
        var stored = savedCaptor.getValue();

        reset(parkingWindowRepository, bookingRepository);
        when(bookingRepository.findByIdempotencyKey("gate-1-seq-2"))
                .thenReturn(Optional.of(stored));

        var different = request("KL02");
        assertThatThrownBy(() -> bookingService.create(different, "gate-1-seq-2"))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        ex ->
                                assertThat(ex.getErrorCode())
                                        .isEqualTo(ErrorCode.IDEMPOTENCY_KEY_REUSED));
        verifyNoInteractions(parkingWindowRepository);
        verify(bookingRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "key with spaces", "key\twith\ttab", "key\u0007bell"})
    void invalidIdempotencyKeyRejectedBeforeDbAccess(String key) {
        var input = request("KL01");
        assertThatThrownBy(() -> bookingService.create(input, key))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        ex ->
                                assertThat(ex.getErrorCode())
                                        .isEqualTo(ErrorCode.INVALID_IDEMPOTENCY_KEY));
        verifyNoInteractions(parkingWindowRepository, bookingRepository);
    }

    @Test
    void overlongIdempotencyKeyRejectedBeforeDbAccess() {
        var input = request("KL01");
        String tooLong = "k".repeat(101);
        assertThatThrownBy(() -> bookingService.create(input, tooLong))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        ex ->
                                assertThat(ex.getErrorCode())
                                        .isEqualTo(ErrorCode.INVALID_IDEMPOTENCY_KEY));
        verifyNoInteractions(parkingWindowRepository, bookingRepository);
    }

    @Test
    void cancelReleasesSpacesAndMarksBookingCancelled() {
        window.reserve(3);
        var booking = new Booking(window, "Arun", "0123456789", Set.of("KL01", "KL02", "KL03"));
        when(bookingRepository.findWindowIdById(99L)).thenReturn(Optional.of(42L));
        when(parkingWindowRepository.findForBooking(42L)).thenReturn(Optional.of(window));
        when(bookingRepository.findForCancellation(99L)).thenReturn(Optional.of(booking));

        var response = bookingService.cancel(99L);

        assertThat(response.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(response.getCancelledAt()).isEqualTo(BEFORE_START);
        assertThat(window.getRemainingSpaces()).isEqualTo(3);
    }

    @Test
    void cancelMissingBookingThrowsNotFound() {
        when(bookingRepository.findWindowIdById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> bookingService.cancel(99L))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.BOOKING_NOT_FOUND));
        verifyNoInteractions(parkingWindowRepository);
    }

    @Test
    void cancelAlreadyCancelledBookingRejectedWithoutReleasingAgain() {
        window.reserve(3);
        var booking = new Booking(window, "Arun", "0123456789", Set.of("KL01", "KL02", "KL03"));
        booking.cancel(BEFORE_START.minusMinutes(1));
        when(bookingRepository.findWindowIdById(99L)).thenReturn(Optional.of(42L));
        when(parkingWindowRepository.findForBooking(42L)).thenReturn(Optional.of(window));
        when(bookingRepository.findForCancellation(99L)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingService.cancel(99L))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        ex ->
                                assertThat(ex.getErrorCode())
                                        .isEqualTo(ErrorCode.BOOKING_ALREADY_CANCELLED));
        assertThat(window.getRemainingSpaces()).isZero();
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 1, 60})
    void cancelAtOrAfterWindowStartIsRejected(long secondsAfterStart) {
        var startedService =
                new BookingService(
                        parkingWindowRepository,
                        bookingRepository,
                        fixedClock(AT_START.plusSeconds(secondsAfterStart)),
                        receipts);
        window.reserve(2);
        var booking = new Booking(window, "Arun", "0123456789", Set.of("KL01", "KL02"));
        when(bookingRepository.findWindowIdById(99L)).thenReturn(Optional.of(42L));
        when(parkingWindowRepository.findForBooking(42L)).thenReturn(Optional.of(window));
        when(bookingRepository.findForCancellation(99L)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> startedService.cancel(99L))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        ex ->
                                assertThat(ex.getErrorCode())
                                        .isEqualTo(ErrorCode.WINDOW_ALREADY_STARTED));
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(booking.getCancelledAt()).isNull();
        assertThat(window.getRemainingSpaces()).isOne();
    }

    @Test
    void cancelAlreadyCancelledBookingAfterWindowStartReportsAlreadyCancelled() {
        var startedService =
                new BookingService(
                        parkingWindowRepository,
                        bookingRepository,
                        fixedClock(AT_START.plusMinutes(5)),
                        receipts);
        var booking = new Booking(window, "Arun", "0123456789", Set.of("KL01"));
        booking.cancel(BEFORE_START);
        when(bookingRepository.findWindowIdById(99L)).thenReturn(Optional.of(42L));
        when(parkingWindowRepository.findForBooking(42L)).thenReturn(Optional.of(window));
        when(bookingRepository.findForCancellation(99L)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> startedService.cancel(99L))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        ex ->
                                assertThat(ex.getErrorCode())
                                        .isEqualTo(ErrorCode.BOOKING_ALREADY_CANCELLED));
    }
}
