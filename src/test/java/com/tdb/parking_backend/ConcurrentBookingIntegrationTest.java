package com.tdb.parking_backend;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ConcurrentBookingIntegrationTest {
    private static final int CAPACITY = 10;
    private static final int CONCURRENT_REQUESTS = 50;
    private static final String WINDOWS = "/api/parking-windows";
    private static final String BOOKINGS = "/api/bookings";

    private final int port;
    private final ObjectMapper json;
    private final JdbcTemplate jdbc;
    private final Environment env;
    private final HttpClient httpClient =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @Autowired
    ConcurrentBookingIntegrationTest(
            @LocalServerPort int port, ObjectMapper json, JdbcTemplate jdbc, Environment env) {
        this.port = port;
        this.json = json;
        this.jdbc = jdbc;
        this.env = env;
    }

    private record BookingAttempt(int status, String vehicleNumber, JsonNode body) {}

    private String baseUrl(int serverPort) {
        return "http://localhost:" + serverPort;
    }

    private long createWindow(int serverPort, int capacity) throws Exception {
        ObjectNode body =
                json.createObjectNode()
                        .put("groundCode", "NLK")
                        .put("date", "2030-12-25")
                        .put("startTime", "10:00:00")
                        .put("capacity", capacity);
        HttpRequest request =
                HttpRequest.newBuilder(URI.create(baseUrl(serverPort) + WINDOWS))
                        .header("Content-Type", "application/json")
                        .timeout(Duration.ofSeconds(30))
                        .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                        .build();
        HttpResponse<String> response =
                httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(201);
        return json.readTree(response.body()).required("payload").required("id").asLong();
    }

    private HttpResponse<String> getWindow(int serverPort, long windowId) throws Exception {
        HttpRequest request =
                HttpRequest.newBuilder(URI.create(baseUrl(serverPort) + WINDOWS + "/" + windowId))
                        .header("Accept", "application/json")
                        .timeout(Duration.ofSeconds(30))
                        .GET()
                        .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private BookingAttempt postBooking(int serverPort, long windowId, int index) throws Exception {
        String vehicleNumber = "KL01AB%04d".formatted(index);
        ObjectNode body =
                json.createObjectNode()
                        .put("parkingWindowId", windowId)
                        .put("pilgrimName", "Pilgrim " + index)
                        .put("phoneNumber", "9876543210");
        body.putArray("vehicleRegistrationNumbers").add(vehicleNumber);

        HttpRequest request =
                HttpRequest.newBuilder(URI.create(baseUrl(serverPort) + BOOKINGS))
                        .header("Content-Type", "application/json")
                        .timeout(Duration.ofSeconds(30))
                        .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                        .build();
        HttpResponse<String> response =
                httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        return new BookingAttempt(
                response.statusCode(), vehicleNumber, json.readTree(response.body()));
    }

    private ConfigurableApplicationContext startSecondInstance() {
        Map<String, Object> properties = new HashMap<>();
        properties.put("server.port", "0");
        properties.put("spring.datasource.hikari.pool-name", "HikariPool-second-instance");
        for (String key :
                List.of(
                        "spring.datasource.url",
                        "spring.datasource.username",
                        "spring.datasource.password",
                        "spring.datasource.driver-class-name")) {
            String value = env.getProperty(key);
            if (value != null) {
                properties.put(key, value);
            }
        }
        return new SpringApplicationBuilder(ParkingBackendApplication.class)
                .profiles("test")
                .initializers(
                        ctx ->
                                ctx.getEnvironment()
                                        .getPropertySources()
                                        .addFirst(
                                                new MapPropertySource(
                                                        "secondInstanceOverrides", properties)))
                .run();
    }

    private void runAndAssertNoOverbooking(List<Integer> targetPorts, long windowId)
            throws Exception {
        assertThat(targetPorts).hasSize(CONCURRENT_REQUESTS);

        var start = new CyclicBarrier(CONCURRENT_REQUESTS);
        var executor = Executors.newFixedThreadPool(CONCURRENT_REQUESTS);
        List<BookingAttempt> results = new ArrayList<>(CONCURRENT_REQUESTS);
        try {
            List<Future<BookingAttempt>> futures = new ArrayList<>(CONCURRENT_REQUESTS);
            for (int i = 0; i < CONCURRENT_REQUESTS; i++) {
                int targetPort = targetPorts.get(i);
                int index = i + 1;
                Callable<BookingAttempt> task =
                        () -> {
                            start.await(15, TimeUnit.SECONDS);
                            return postBooking(targetPort, windowId, index);
                        };
                futures.add(executor.submit(task));
            }
            for (Future<BookingAttempt> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
        } finally {
            executor.shutdownNow();
        }

        List<BookingAttempt> succeeded = results.stream().filter(r -> r.status() == 201).toList();
        List<BookingAttempt> rejected = results.stream().filter(r -> r.status() == 409).toList();

        assertThat(succeeded)
                .as(
                        "Exactly %d bookings should succeed; statuses=%s",
                        CAPACITY, results.stream().map(BookingAttempt::status).toList())
                .hasSize(CAPACITY);
        assertThat(rejected).hasSize(CONCURRENT_REQUESTS - CAPACITY);
        var receipts =
                succeeded.stream()
                        .map(
                                attempt ->
                                        attempt.body()
                                                .required("payload")
                                                .required("receiptNumber")
                                                .asText())
                        .toList();
        assertThat(receipts).doesNotHaveDuplicates();
        var sequences =
                receipts.stream()
                        .mapToLong(
                                receipt ->
                                        Long.parseLong(
                                                receipt.substring(receipt.lastIndexOf('/') + 1)))
                        .sorted()
                        .toArray();
        assertThat(sequences[sequences.length - 1] - sequences[0]).isEqualTo(CAPACITY - 1);
        assertThat(succeeded)
                .allSatisfy(
                        attempt -> {
                            assertThat(attempt.body().required("message").asText())
                                    .isEqualTo("SUCCESS");
                            assertThat(
                                            attempt.body()
                                                    .required("payload")
                                                    .required("numberOfSpaces")
                                                    .asInt())
                                    .isOne();
                        });
        assertThat(rejected)
                .allSatisfy(
                        attempt ->
                                assertThat(attempt.body().required("error").asText())
                                        .isEqualTo("INSUFFICIENT_SPACES"));

        // Verify via API and directly in the database that exactly 10 spaces were sold.
        HttpResponse<String> windowResponse = getWindow(targetPorts.get(0), windowId);
        assertThat(windowResponse.statusCode()).isEqualTo(200);
        JsonNode payload = json.readTree(windowResponse.body()).required("payload");
        assertThat(payload.required("capacity").asInt()).isEqualTo(CAPACITY);
        assertThat(payload.required("remainingSpaces").asInt()).isZero();

        Integer remainingSpaces =
                jdbc.queryForObject(
                        "SELECT remaining_spaces FROM parking_windows WHERE id = ?",
                        Integer.class,
                        windowId);
        Integer soldSpaces =
                jdbc.queryForObject(
                        "SELECT capacity - remaining_spaces FROM parking_windows WHERE id = ?",
                        Integer.class,
                        windowId);
        Long bookingCount =
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM bookings WHERE parking_window_id = ?",
                        Long.class,
                        windowId);
        Integer totalBookedSpaces =
                jdbc.queryForObject(
                        "SELECT COALESCE(SUM(number_of_spaces), 0) FROM bookings WHERE parking_window_id = ?",
                        Integer.class,
                        windowId);
        List<String> persistedVehicles =
                jdbc.queryForList(
                        """
                        SELECT v.vehicle_number
                        FROM booking_vehicles v
                        JOIN bookings b ON v.booking_id = b.id
                        WHERE b.parking_window_id = ?
                        """,
                        String.class,
                        windowId);

        assertThat(remainingSpaces).isZero();
        assertThat(soldSpaces).isEqualTo(CAPACITY);
        assertThat(bookingCount).isEqualTo(CAPACITY);
        assertThat(totalBookedSpaces).isEqualTo(CAPACITY);
        assertThat(persistedVehicles).hasSize(CAPACITY);
        assertThat(new HashSet<>(persistedVehicles))
                .hasSize(CAPACITY)
                .containsExactlyInAnyOrderElementsOf(
                        succeeded.stream().map(BookingAttempt::vehicleNumber).toList());
    }

    @Test
    void fiftySimultaneousRequestsSellExactlyCapacity() throws Exception {
        long windowId = createWindow(port, CAPACITY);
        List<Integer> targets = new ArrayList<>(CONCURRENT_REQUESTS);
        for (int i = 0; i < CONCURRENT_REQUESTS; i++) {
            targets.add(port);
        }
        runAndAssertNoOverbooking(targets, windowId);
    }

    @Test
    void fiftySimultaneousRequestsAcrossTwoInstancesSellExactlyCapacity() throws Exception {
        long windowId = createWindow(port, CAPACITY);
        try (ConfigurableApplicationContext secondApp = startSecondInstance()) {
            int secondPort =
                    ((ServletWebServerApplicationContext) secondApp).getWebServer().getPort();
            assertThat(secondPort).isNotEqualTo(port);

            // Alternate requests evenly between the two running instances (25 each).
            List<Integer> targets = new ArrayList<>(CONCURRENT_REQUESTS);
            for (int i = 0; i < CONCURRENT_REQUESTS; i++) {
                targets.add(i % 2 == 0 ? port : secondPort);
            }
            runAndAssertNoOverbooking(targets, windowId);
        }
    }
}
