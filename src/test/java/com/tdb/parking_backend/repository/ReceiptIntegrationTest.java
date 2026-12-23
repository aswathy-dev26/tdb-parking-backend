package com.tdb.parking_backend.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;

import com.tdb.parking_backend.dto.CreateBookingRequest;
import com.tdb.parking_backend.entity.ParkingWindow;
import com.tdb.parking_backend.service.BookingService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@ActiveProfiles("test")
class ReceiptIntegrationTest {
    @Autowired BookingService service;
    @Autowired ParkingWindowRepository windows;
    @Autowired ReceiptSequenceRepository receipts;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoBean Clock clock;

    @BeforeEach
    void setClock() {
        at("2027-03-31T18:29:59Z");
    }

    private void at(String instant) {
        Clock fixed = Clock.fixed(Instant.parse(instant), ZoneId.of("Asia/Kolkata"));
        doAnswer(call -> fixed.withZone(call.getArgument(0))).when(clock).withZone(any());
        lenient().when(clock.instant()).thenReturn(fixed.instant());
        lenient().when(clock.getZone()).thenReturn(fixed.getZone());
    }

    @Test
    void aprilFirstStartsNewSequenceAndMarchReceiptsRemainUnchanged() {
        String ground = UUID.randomUUID().toString().substring(0, 16);
        long id = window(ground);
        var march = service.create(request(id, "KL01"));
        assertThat(march.getReceiptNumber()).isEqualTo(ground + "/2026-27/000001");
        assertThat(service.create(request(id, "KL02")).getReceiptNumber())
                .isEqualTo(ground + "/2026-27/000002");
        at("2027-03-31T18:30:00Z");
        assertThat(service.create(request(id, "KL03")).getReceiptNumber())
                .isEqualTo(ground + "/2027-28/000001");
        assertThat(service.get(march.getId()).getReceiptNumber())
                .isEqualTo(march.getReceiptNumber());
    }

    @Test
    void unrelatedGroundAndYearAllocateWhileAnotherCounterIsLocked() {
        String ground = UUID.randomUUID().toString().substring(0, 16);
        var transaction = new TransactionTemplate(transactionManager);
        var pool = Executors.newSingleThreadExecutor();
        try {
            transaction.executeWithoutResult(
                    status -> {
                        assertThat(receipts.nextSequence(ground, 2026)).isOne();
                        var result =
                                pool.submit(
                                        () ->
                                                transaction.execute(
                                                        ignored ->
                                                                List.of(
                                                                        receipts.nextSequence(
                                                                                ground + "B", 2026),
                                                                        receipts.nextSequence(
                                                                                ground, 2027))));
                        try {
                            assertThat(result.get(5, TimeUnit.SECONDS)).containsExactly(1L, 1L);
                        } catch (Exception ex) {
                            throw new AssertionError(
                                    "Unrelated counters must not wait for this transaction", ex);
                        }
                        status.setRollbackOnly();
                    });
            Long sequence = transaction.execute(status -> receipts.nextSequence(ground, 2026));
            assertThat(sequence).isEqualTo(1L);
        } finally {
            pool.shutdownNow();
        }
    }

    private long window(String ground) {
        return windows.save(
                        new ParkingWindow(ground, LocalDate.of(2030, 12, 25), LocalTime.NOON, 50))
                .getId();
    }

    private CreateBookingRequest request(long window, String vehicle) {
        return new CreateBookingRequest(window, "Arun", "0123456789", List.of(vehicle));
    }

    @Test
    void simultaneousDifferentWindowsShareGroundSequenceAndOtherGroundStartsAtOne()
            throws Exception {
        String ground = UUID.randomUUID().toString().substring(0, 16);
        long first = window(ground);
        long second = window(ground);
        var pool = Executors.newFixedThreadPool(8);
        try {
            var tasks = new ArrayList<Callable<String>>();
            for (int i = 0; i < 24; i++) {
                int index = i;
                tasks.add(
                        () ->
                                service.create(
                                                request(
                                                        index % 2 == 0 ? first : second,
                                                        "KL" + index))
                                        .getReceiptNumber());
            }
            var numbers = new HashSet<Long>();
            for (var result : pool.invokeAll(tasks)) {
                String receipt = result.get(20, TimeUnit.SECONDS);
                numbers.add(Long.parseLong(receipt.substring(receipt.lastIndexOf('/') + 1)));
            }
            assertThat(numbers).hasSize(24).contains(1L, 24L);
            assertThat(service.create(request(window(ground + "B"), "KL99")).getReceiptNumber())
                    .endsWith("/000001");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void failedBookingDoesNotConsumeNumberAndRetriesAndCancellationRetainReceipt() {
        long window = window(UUID.randomUUID().toString().substring(0, 16));
        assertThatThrownBy(() -> service.create(request(window, "X".repeat(21))))
                .isInstanceOf(RuntimeException.class);
        var request = request(window, "KL01");
        String key = UUID.randomUUID().toString();
        var first = service.create(request, key);
        assertThat(first.getReceiptNumber()).endsWith("/000001");
        assertThat(service.create(request, key).getReceiptNumber())
                .isEqualTo(first.getReceiptNumber());
        assertThat(service.cancel(first.getId()).getReceiptNumber())
                .isEqualTo(first.getReceiptNumber());
        assertThatThrownBy(() -> service.create(request(window, "X".repeat(21))))
                .isInstanceOf(RuntimeException.class);
        assertThat(service.create(request(window, "KL02")).getReceiptNumber()).endsWith("/000002");
    }
}
