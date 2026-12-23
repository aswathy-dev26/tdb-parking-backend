package com.tdb.parking_backend.exception;

import lombok.Getter;

import java.io.Serial;

@Getter
public class ApiException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    private final ErrorCode errorCode;

    public ApiException(ErrorCode errorCode, Object... arguments) {
        super(errorCode.getMessage().formatted(arguments));
        this.errorCode = errorCode;
    }
}
