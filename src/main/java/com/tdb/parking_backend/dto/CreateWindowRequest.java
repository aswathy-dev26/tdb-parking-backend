package com.tdb.parking_backend.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.OptBoolean;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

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

    @NotNull @Positive private Integer capacity;
}
