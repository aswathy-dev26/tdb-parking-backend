package com.tdb.parking_backend.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@AllArgsConstructor
public final class Response<T> {
    private static final String SUCCESS = "SUCCESS";

    private final T payload;
    private final String message;

    public static <T> Response<T> success(T payload) {
        return Response.<T>builder()
                .payload(payload)
                .message(SUCCESS)
                .build();
    }
}
