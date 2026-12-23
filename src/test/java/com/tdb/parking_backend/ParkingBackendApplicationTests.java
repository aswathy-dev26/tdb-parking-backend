package com.tdb.parking_backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ParkingBackendApplicationTests {
    private static final String WINDOWS = "/api/parking-windows";
    private static final String BOOKINGS = "/api/bookings";
    private static final String WINDOW =
            """
            {"groundCode":"NLK","date":"2030-12-25","startTime":"10:00:00","capacity":10}
            """;

    private final MockMvc mvc;
    private final ObjectMapper json;

    @Autowired
    ParkingBackendApplicationTests(MockMvc mvc, ObjectMapper json) {
        this.mvc = mvc;
        this.json = json;
    }

    private ResultActions send(String path, ObjectNode body) throws Exception {
        return mvc.perform(post(path).contentType(APPLICATION_JSON).content(body.toString()));
    }

    private ResultActions sendWithKey(String path, ObjectNode body, String idempotencyKey)
            throws Exception {
        return mvc.perform(
                post(path)
                        .contentType(APPLICATION_JSON)
                        .header("Idempotency-Key", idempotencyKey)
                        .content(body.toString()));
    }

    private JsonNode created(String path, ObjectNode body) throws Exception {
        var result = send(path, body).andExpect(status().isCreated()).andReturn();
        var response = json.readTree(result.getResponse().getContentAsByteArray());
        assertThat(response.required("message").asText()).isEqualTo("SUCCESS");
        return response.required("payload");
    }

    private ObjectNode window() throws Exception {
        return (ObjectNode) json.readTree(WINDOW);
    }

    private ObjectNode booking(long windowId, int count) {
        var body =
                json.createObjectNode()
                        .put("parkingWindowId", windowId)
                        .put("pilgrimName", "Arun Kumar")
                        .put("phoneNumber", "9876543210");
        var numbers = body.putArray("vehicleRegistrationNumbers");
        for (int i = 0; i < count; i++) {
            numbers.add("KL01AB" + (1234 + i));
        }
        return body;
    }

    private void error(ResultActions result, int expected) throws Exception {
        result.andExpect(status().is(expected))
                .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(expected))
                .andExpect(jsonPath("$.error").isNotEmpty())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    private void remaining(long id, int count) throws Exception {
        mvc.perform(get(WINDOWS + "/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("SUCCESS"))
                .andExpect(jsonPath("$.payload.remainingSpaces").value(count));
    }

    @Test
    void bookingAndRejectedOverbookingPreserveCapacity() throws Exception {
        var window = created(WINDOWS, window());
        assertThat(window.required("remainingSpaces").asInt()).isEqualTo(10);
        long id = window.required("id").asLong();
        var request = booking(id, 3);
        var saved = created(BOOKINGS, request);
        assertThat(saved.required("numberOfSpaces").asInt()).isEqualTo(3);
        assertThat(saved.required("createdAt").asText()).isNotBlank().isNotEqualTo("null");
        assertThat(saved.get("vehicleRegistrationNumbers"))
                .isEqualTo(request.get("vehicleRegistrationNumbers"));
        remaining(id, 7);
        var rejected = send(BOOKINGS, booking(id, 8));
        error(rejected, 409);
        rejected.andExpect(jsonPath("$.error").value("INSUFFICIENT_SPACES"))
                .andExpect(jsonPath("$.message").value("Only 7 parking spaces are available."));
        remaining(id, 7);
        var retrieved =
                mvc.perform(get(BOOKINGS + "/" + saved.required("id").asLong()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.message").value("SUCCESS"))
                        .andReturn()
                        .getResponse();
        assertThat(json.readTree(retrieved.getContentAsByteArray()).required("payload"))
                .isEqualTo(saved);
    }

    @Test
    void frameworkErrorsUseJsonAndPreserveAllowedMethods() throws Exception {
        var missing = mvc.perform(get("/api/unknown"));
        error(missing, 404);
        missing.andExpect(jsonPath("$.error").value("ENDPOINT_NOT_FOUND"));

        var method = mvc.perform(delete(BOOKINGS));
        error(method, 405);
        method.andExpect(header().exists("Allow"))
                .andExpect(jsonPath("$.error").value("METHOD_NOT_ALLOWED"));

        long id = created(WINDOWS, window()).required("id").asLong();
        var unacceptable = mvc.perform(get(WINDOWS + "/" + id).accept("text/plain"));
        error(unacceptable, 406);
        unacceptable.andExpect(jsonPath("$.error").value("NOT_ACCEPTABLE"));

        var unsupported = mvc.perform(post(WINDOWS).contentType("text/plain").content(WINDOW));
        error(unsupported, 415);
        unsupported.andExpect(jsonPath("$.error").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    void missingAndInvalidIds() throws Exception {
        error(mvc.perform(get(BOOKINGS + "/" + Long.MAX_VALUE)), 404);
        error(mvc.perform(get(WINDOWS + "/" + Long.MAX_VALUE)), 404);
        error(send(BOOKINGS, booking(Long.MAX_VALUE, 1)), 404);
        error(mvc.perform(get(BOOKINGS + "/abc")), 400);
        error(mvc.perform(get(WINDOWS + "/0")), 400);
        error(mvc.perform(post(BOOKINGS).contentType(APPLICATION_JSON).content("{")), 400);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"groundCode\":\" \"}",
                "{\"capacity\":0}",
                "{\"capacity\":-1}",
                "{\"date\":null}",
                "{\"date\":\"2030-02-30\"}",
                "{\"startTime\":null}",
                "{\"startTime\":\"25:00:00\"}",
                "{\"remainingSpaces\":9}",
                "{\"capacity\":1.5}"
            })
    void invalidWindow(String changes) throws Exception {
        error(send(WINDOWS, window().setAll((ObjectNode) json.readTree(changes))), 400);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"pilgrimName\":\" \"}",
                "{\"phoneNumber\":null}",
                "{\"phoneNumber\":\"abc\"}",
                "{\"parkingWindowId\":0}",
                "{\"parkingWindowId\":null}",
                "{\"numberOfSpaces\":1}",
                "{\"vehicleRegistrationNumbers\":[\"---\"]}",
                "{\"vehicleRegistrationNumbers\":[]}",
                "{\"vehicleRegistrationNumbers\":[\" \"]}",
                "{\"vehicleRegistrationNumbers\":[\"KL01\",\" kl01 \"]}"
            })
    void invalidBooking(String changes) throws Exception {
        error(send(BOOKINGS, booking(1, 1).setAll((ObjectNode) json.readTree(changes))), 400);
    }

    @ParameterizedTest
    @ValueSource(strings = {"groundCode", "date", "startTime", "capacity"})
    void missingWindowField(String field) throws Exception {
        var body = window();
        body.remove(field);
        send(WINDOWS, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.startsWith(field)));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "parkingWindowId",
                "pilgrimName",
                "phoneNumber",
                "vehicleRegistrationNumbers"
            })
    void missingBookingField(String field) throws Exception {
        var body = booking(1, 1);
        body.remove(field);
        send(BOOKINGS, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.startsWith(field)));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "123456789",
                "1234567890123456",
                "98765 43210",
                "+919876543210",
                "",
                "12345abcde"
            })
    void invalidPhoneNumber(String phone) throws Exception {
        send(BOOKINGS, booking(1, 1).put("phoneNumber", phone))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "0", "1.5", "abc", "9223372036854775808"})
    void invalidPathIds(String id) throws Exception {
        for (String endpoint : List.of(WINDOWS, BOOKINGS)) {
            mvc.perform(get(endpoint + "/" + id))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("INVALID_ID"));
        }
    }

    @Test
    void acceptsInclusiveLimitsAndPreservesVehicleOrder() throws Exception {
        var body =
                window().put("groundCode", "G".repeat(20))
                        .put("date", "2032-02-29")
                        .put("startTime", "23:59:59")
                        .put("capacity", 2);
        var savedWindow = created(WINDOWS, body);
        long id = savedWindow.required("id").asLong();
        assertThat(savedWindow.required("date").asText()).isEqualTo("2032-02-29");
        assertThat(savedWindow.required("startTime").asText()).isEqualTo("23:59:59");
        var request =
                booking(id, 0)
                        .put("pilgrimName", "A".repeat(100))
                        .put("phoneNumber", "012345678901234");
        request.putArray("vehicleRegistrationNumbers").add("Z".repeat(20)).add(" kl-01 ab 1234 ");
        var saved = created(BOOKINGS, request);
        mvc.perform(get(BOOKINGS + "/" + saved.required("id").asLong()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payload.parkingWindowId").value((int) id))
                .andExpect(jsonPath("$.payload.pilgrimName").value("A".repeat(100)))
                .andExpect(jsonPath("$.payload.phoneNumber").value("012345678901234"))
                .andExpect(
                        jsonPath("$.payload.vehicleRegistrationNumbers[0]").value("Z".repeat(20)))
                .andExpect(
                        jsonPath("$.payload.vehicleRegistrationNumbers[1]").value("KL-01 AB 1234"));
        remaining(id, 0);
    }

    @Test
    void invalidFieldsCannotConsumeSpaces() throws Exception {
        error(send(WINDOWS, window().put("groundCode", "G".repeat(21))), 400);
        long id = created(WINDOWS, window()).required("id").asLong();
        error(send(BOOKINGS, booking(id, 1).put("pilgrimName", "A".repeat(101))), 400);
        var body = booking(id, 1);
        body.putArray("vehicleRegistrationNumbers").add("Z".repeat(21));
        error(send(BOOKINGS, body), 400);
        body.putArray("vehicleRegistrationNumbers").add("KL01").addNull();
        error(send(BOOKINGS, body), 400);
        body.putArray("vehicleRegistrationNumbers").add("KL01").add(" kl01 ");
        send(BOOKINGS, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("DUPLICATE_VEHICLE"));
        remaining(id, 10);
    }

    @Test
    void serverManagedFieldsAreRejected() throws Exception {
        send(WINDOWS, window().put("remainingSpaces", 10))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("UNKNOWN_FIELD"));
        long id = created(WINDOWS, window()).required("id").asLong();
        for (String field : List.of("numberOfSpaces", "id", "createdAt", "remainingSpaces")) {
            send(BOOKINGS, booking(id, 1).put(field, 1))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("UNKNOWN_FIELD"))
                    .andExpect(jsonPath("$.message").value("Unexpected field: " + field));
        }
        remaining(id, 10);
    }

    @Test
    void successiveBookingsAffectOnlyTheirOwnWindow() throws Exception {
        long first = created(WINDOWS, window()).required("id").asLong();
        long second = created(WINDOWS, window().put("groundCode", "SOUTH")).required("id").asLong();
        created(BOOKINGS, booking(first, 3));
        var next = booking(first, 0);
        var numbers = next.putArray("vehicleRegistrationNumbers");
        for (int i = 1; i <= 7; i++) {
            numbers.add("KL02AB" + i);
        }
        created(BOOKINGS, next);
        error(send(BOOKINGS, booking(first, 1)), 409);
        remaining(first, 0);
        remaining(second, 10);
        created(BOOKINGS, booking(second, 1));
        remaining(second, 9);
        remaining(first, 0);
    }

    @Test
    void onlyOneRequestCanReserveLastSpace() throws Exception {
        long id = created(WINDOWS, window().put("capacity", 1)).required("id").asLong();
        var start = new CyclicBarrier(2);
        Callable<Integer> reserve =
                () -> {
                    start.await(5, TimeUnit.SECONDS);
                    return send(BOOKINGS, booking(id, 1)).andReturn().getResponse().getStatus();
                };
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(reserve);
            var second = executor.submit(reserve);
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        } finally {
            executor.shutdownNow();
        }
        remaining(id, 0);
    }

    @Test
    void resentBookingWithSameIdempotencyKeyReturnsSameBooking() throws Exception {
        long id = created(WINDOWS, window().put("capacity", 3)).required("id").asLong();
        var request = booking(id, 3);
        String key = "gate-1-retry-test";

        var firstResult =
                sendWithKey(BOOKINGS, request, key).andExpect(status().isCreated()).andReturn();
        var firstPayload =
                json.readTree(firstResult.getResponse().getContentAsByteArray())
                        .required("payload");
        remaining(id, 0);

        // Retry with the exact same request even though the window is now full.
        var retryResult =
                sendWithKey(BOOKINGS, request, key).andExpect(status().isCreated()).andReturn();
        var retryPayload =
                json.readTree(retryResult.getResponse().getContentAsByteArray())
                        .required("payload");
        assertThat(retryPayload).isEqualTo(firstPayload);
        remaining(id, 0);

        // Normalized-equivalent whitespace/case also returns the same booking.
        var normalizedCopy = request.deepCopy().put("pilgrimName", "  Arun Kumar  ");
        var normalizedVehicles = normalizedCopy.putArray("vehicleRegistrationNumbers");
        request.get("vehicleRegistrationNumbers")
                .forEach(v -> normalizedVehicles.add(" " + v.asText().toLowerCase() + " "));
        var normalizedResult =
                sendWithKey(BOOKINGS, normalizedCopy, " " + key + " ")
                        .andExpect(status().isCreated())
                        .andReturn();
        var normalizedPayload =
                json.readTree(normalizedResult.getResponse().getContentAsByteArray())
                        .required("payload");
        assertThat(normalizedPayload).isEqualTo(firstPayload);
        remaining(id, 0);
    }

    @Test
    void reusingIdempotencyKeyForDifferentRequestIsRejected() throws Exception {
        long window1 = created(WINDOWS, window()).required("id").asLong();
        long window2 =
                created(WINDOWS, window().put("groundCode", "SOUTH")).required("id").asLong();
        String key = "gate-1-reuse-test";

        sendWithKey(BOOKINGS, booking(window1, 1), key).andExpect(status().isCreated());

        var conflicts =
                List.of(
                        booking(window2, 1),
                        booking(window1, 1).put("pilgrimName", "Different Pilgrim"),
                        booking(window1, 1).put("phoneNumber", "9999999999"),
                        booking(window1, 2));
        for (var conflict : conflicts) {
            var rejected = sendWithKey(BOOKINGS, conflict, key);
            error(rejected, 409);
            rejected.andExpect(jsonPath("$.error").value("IDEMPOTENCY_KEY_REUSED"));
        }
        remaining(window1, 9);
        remaining(window2, 10);
    }

    @Test
    void invalidIdempotencyKeyDoesNotConsumeSpaces() throws Exception {
        long id = created(WINDOWS, window()).required("id").asLong();
        for (String badKey : List.of("", "   ", "has space", "x".repeat(101))) {
            var rejected = sendWithKey(BOOKINGS, booking(id, 1), badKey);
            error(rejected, 400);
            rejected.andExpect(jsonPath("$.error").value("INVALID_IDEMPOTENCY_KEY"));
        }
        remaining(id, 10);
    }

    @Test
    void identicalRequestsWithoutIdempotencyKeyCreateSeparateBookings() throws Exception {
        long id = created(WINDOWS, window().put("capacity", 2)).required("id").asLong();
        var request = booking(id, 1);
        long firstId = created(BOOKINGS, request).required("id").asLong();
        long secondId = created(BOOKINGS, request).required("id").asLong();
        assertThat(secondId).isNotEqualTo(firstId);
        remaining(id, 0);
    }

    @Test
    void simultaneousRetriesWithSameIdempotencyKeyCreateSingleBooking() throws Exception {
        long id = created(WINDOWS, window().put("capacity", 1)).required("id").asLong();
        var request = booking(id, 1);
        String key = "gate-1-concurrent-retry";
        int threads = 10;
        var start = new CyclicBarrier(threads);
        Callable<JsonNode> reserve =
                () -> {
                    start.await(10, TimeUnit.SECONDS);
                    var response =
                            sendWithKey(BOOKINGS, request, key)
                                    .andExpect(status().isCreated())
                                    .andReturn()
                                    .getResponse();
                    return json.readTree(response.getContentAsByteArray()).required("payload");
                };
        var executor = Executors.newFixedThreadPool(threads);
        try {
            var futures = new java.util.ArrayList<java.util.concurrent.Future<JsonNode>>(threads);
            for (int i = 0; i < threads; i++) {
                futures.add(executor.submit(reserve));
            }
            JsonNode expected = futures.get(0).get(15, TimeUnit.SECONDS);
            for (var future : futures) {
                assertThat(future.get(15, TimeUnit.SECONDS)).isEqualTo(expected);
            }
        } finally {
            executor.shutdownNow();
        }
        remaining(id, 0);
    }

    @Test
    void simultaneousSameIdempotencyKeyOnDifferentWindowsAllowsOnlyOne() throws Exception {
        long window1 = created(WINDOWS, window().put("capacity", 2)).required("id").asLong();
        long window2 = created(WINDOWS, window().put("capacity", 2)).required("id").asLong();
        String key = "gate-1-cross-window-race";
        var start = new CyclicBarrier(2);
        Callable<Integer> book1 =
                () -> {
                    start.await(10, TimeUnit.SECONDS);
                    return sendWithKey(BOOKINGS, booking(window1, 1), key)
                            .andReturn()
                            .getResponse()
                            .getStatus();
                };
        Callable<Integer> book2 =
                () -> {
                    start.await(10, TimeUnit.SECONDS);
                    return sendWithKey(BOOKINGS, booking(window2, 1), key)
                            .andReturn()
                            .getResponse()
                            .getStatus();
                };
        var executor = Executors.newFixedThreadPool(2);
        try {
            var r1 = executor.submit(book1);
            var r2 = executor.submit(book2);
            int s1 = r1.get(15, TimeUnit.SECONDS);
            int s2 = r2.get(15, TimeUnit.SECONDS);
            assertThat(List.of(s1, s2)).containsExactlyInAnyOrder(201, 409);
            if (s1 == 201) {
                remaining(window1, 1);
                remaining(window2, 2);
            } else {
                remaining(window1, 2);
                remaining(window2, 1);
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void cancellingThreeSpaceBookingInFullWindowRestoresThreeSpaces() throws Exception {
        long windowId = created(WINDOWS, window().put("capacity", 3)).required("id").asLong();
        var booked = created(BOOKINGS, booking(windowId, 3));
        long bookingId = booked.required("id").asLong();
        assertThat(booked.required("status").asText()).isEqualTo("CONFIRMED");
        assertThat(booked.get("cancelledAt").isNull()).isTrue();
        remaining(windowId, 0);

        var cancelledResponse =
                mvc.perform(post(BOOKINGS + "/" + bookingId + "/cancel"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.message").value("SUCCESS"))
                        .andExpect(jsonPath("$.payload.id").value((int) bookingId))
                        .andExpect(jsonPath("$.payload.status").value("CANCELLED"))
                        .andExpect(jsonPath("$.payload.cancelledAt").isNotEmpty())
                        .andReturn()
                        .getResponse();
        var cancelledPayload =
                json.readTree(cancelledResponse.getContentAsByteArray()).required("payload");
        remaining(windowId, 3);

        // GET reflects the cancelled status and timestamp.
        var fetched =
                mvc.perform(get(BOOKINGS + "/" + bookingId))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse();
        assertThat(json.readTree(fetched.getContentAsByteArray()).required("payload"))
                .isEqualTo(cancelledPayload);

        // Cancelling again is rejected with 409 and does not double-release spaces.
        var secondCancel = mvc.perform(post(BOOKINGS + "/" + bookingId + "/cancel"));
        error(secondCancel, 409);
        secondCancel.andExpect(jsonPath("$.error").value("BOOKING_ALREADY_CANCELLED"));
        remaining(windowId, 3);
    }

    @Test
    void cancellingBookingForStartedWindowIsRejected() throws Exception {
        long windowId =
                created(WINDOWS, window().put("date", "2020-01-01").put("capacity", 3))
                        .required("id")
                        .asLong();
        long bookingId = created(BOOKINGS, booking(windowId, 3)).required("id").asLong();
        remaining(windowId, 0);

        var rejected = mvc.perform(post(BOOKINGS + "/" + bookingId + "/cancel"));
        error(rejected, 409);
        rejected.andExpect(jsonPath("$.error").value("WINDOW_ALREADY_STARTED"));
        remaining(windowId, 0);
        mvc.perform(get(BOOKINGS + "/" + bookingId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payload.status").value("CONFIRMED"));
    }

    @Test
    void cancellingMissingOrInvalidBookingId() throws Exception {
        var missing = mvc.perform(post(BOOKINGS + "/" + Long.MAX_VALUE + "/cancel"));
        error(missing, 404);
        missing.andExpect(jsonPath("$.error").value("BOOKING_NOT_FOUND"));
        mvc.perform(post(BOOKINGS + "/0/cancel"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_ID"));
    }

    @Test
    void simultaneousCancellationsReleaseSpacesOnlyOnce() throws Exception {
        long windowId = created(WINDOWS, window().put("capacity", 3)).required("id").asLong();
        long bookingId = created(BOOKINGS, booking(windowId, 3)).required("id").asLong();
        remaining(windowId, 0);

        int threads = 10;
        var start = new CyclicBarrier(threads);
        Callable<Integer> cancel =
                () -> {
                    start.await(10, TimeUnit.SECONDS);
                    return mvc.perform(post(BOOKINGS + "/" + bookingId + "/cancel"))
                            .andReturn()
                            .getResponse()
                            .getStatus();
                };
        var executor = Executors.newFixedThreadPool(threads);
        try {
            var futures = new java.util.ArrayList<java.util.concurrent.Future<Integer>>(threads);
            for (int i = 0; i < threads; i++) {
                futures.add(executor.submit(cancel));
            }
            var statuses = new java.util.ArrayList<Integer>(threads);
            for (var future : futures) {
                statuses.add(future.get(15, TimeUnit.SECONDS));
            }
            assertThat(statuses.stream().filter(s -> s == 200).count()).isOne();
            assertThat(statuses.stream().filter(s -> s == 409).count()).isEqualTo(threads - 1);
        } finally {
            executor.shutdownNow();
        }
        remaining(windowId, 3);
    }

    @Test
    void retryingIdempotentCreateAfterCancellationReturnsCancelledBooking() throws Exception {
        long windowId = created(WINDOWS, window().put("capacity", 2)).required("id").asLong();
        var request = booking(windowId, 2);
        String key = "gate-1-cancel-then-retry";

        var originalPayload =
                json.readTree(
                                sendWithKey(BOOKINGS, request, key)
                                        .andExpect(status().isCreated())
                                        .andReturn()
                                        .getResponse()
                                        .getContentAsByteArray())
                        .required("payload");
        long bookingId = originalPayload.required("id").asLong();

        mvc.perform(post(BOOKINGS + "/" + bookingId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payload.status").value("CANCELLED"));
        remaining(windowId, 2);

        // A delayed retry returns the existing cancelled booking and does not consume spaces.
        sendWithKey(BOOKINGS, request, key)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.payload.id").value((int) bookingId))
                .andExpect(jsonPath("$.payload.status").value("CANCELLED"));
        remaining(windowId, 2);
    }
}
