package com.tdb.parking_backend.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.OptBoolean;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateWindowRequest {
    @NotBlank
    @Size(max = 20)
    private String groundCode;

    @NotNull
    @JsonFormat(pattern = "uuuu-MM-dd", lenient = OptBoolean.FALSE)
    private LocalDate date;

    @NotNull
    @JsonFormat(pattern = "HH:mm:ss", lenient = OptBoolean.FALSE)
    private LocalTime startTime;

    @NotNull
    @Positive
    private Integer capacity;
}
