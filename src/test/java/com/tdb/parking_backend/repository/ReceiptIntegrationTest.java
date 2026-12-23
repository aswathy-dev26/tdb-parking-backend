package com.tdb.parking_backend.repository;

import com.tdb.parking_backend.dto.CreateBookingRequest;
import com.tdb.parking_backend.entity.ParkingWindow;
import com.tdb.parking_backend.service.BookingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class ReceiptIntegrationTest {
    @Autowired BookingService service;
    @Autowired ParkingWindowRepository windows;

    long window(String ground) {
        return windows.save(new ParkingWindow(ground, LocalDate.of(2030, 12, 25), LocalTime.NOON, 50)).getId();
    }
    CreateBookingRequest request(long window, String vehicle) {
        return new CreateBookingRequest(window, "Arun", "0123456789", List.of(vehicle));
    }
    @Test
    void simultaneousDifferentWindowsShareGroundSequenceAndOtherGroundStartsAtOne() throws Exception {
        String ground = UUID.randomUUID().toString().substring(0, 16);
        long first = window(ground), second = window(ground);
        var pool = Executors.newFixedThreadPool(8);
        try {
            var tasks = new ArrayList<Callable<String>>();
            for (int i = 0; i < 24; i++) {
                int index = i;
                tasks.add(() -> service.create(request(index % 2 == 0 ? first : second, "KL" + index)).getReceiptNumber());
            }
            var numbers = new HashSet<Long>();
            for (var result : pool.invokeAll(tasks)) {
                String receipt = result.get(20, TimeUnit.SECONDS);
                numbers.add(Long.parseLong(receipt.substring(receipt.lastIndexOf('/') + 1)));
            }
            assertThat(numbers).hasSize(24).contains(1L, 24L);
            assertThat(service.create(request(window(ground + "B"), "KL99")).getReceiptNumber()).endsWith("/000001");
        } finally { pool.shutdownNow(); }
    }
    @Test
    void failedBookingDoesNotConsumeNumberAndRetriesAndCancellationRetainReceipt() {
        long window = window(UUID.randomUUID().toString().substring(0, 16));
        assertThatThrownBy(() -> service.create(request(window, "X".repeat(21)))).isInstanceOf(RuntimeException.class);
        var request = request(window, "KL01");
        String key = UUID.randomUUID().toString();
        var first = service.create(request, key);
        assertThat(first.getReceiptNumber()).endsWith("/000001");
        assertThat(service.create(request, key).getReceiptNumber()).isEqualTo(first.getReceiptNumber());
        assertThat(service.cancel(first.getId()).getReceiptNumber()).isEqualTo(first.getReceiptNumber());
        assertThat(service.create(request(window, "KL02")).getReceiptNumber()).endsWith("/000002");
    }
}
