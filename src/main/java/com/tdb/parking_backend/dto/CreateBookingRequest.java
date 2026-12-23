package com.tdb.parking_backend.dto;

import com.tdb.parking_backend.exception.ErrorCode;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateBookingRequest {
    @NotNull
    @Positive
    private Long parkingWindowId;

    @NotBlank
    @Size(max = 100)
    private String pilgrimName;

    @NotNull
    @Pattern(regexp = "\\d{10,15}", message = ErrorCode.PHONE_FORMAT)
    private String phoneNumber;

    @NotEmpty
    private List<@NotBlank @Size(max = 20)
            @Pattern(regexp = "[ -]*[A-Za-z0-9][A-Za-z0-9 -]*", message = ErrorCode.VEHICLE_FORMAT)
            String> vehicleRegistrationNumbers;
}
