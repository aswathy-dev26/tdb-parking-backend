package com.tdb.parking_backend.dto;

import com.tdb.parking_backend.exception.ErrorCode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateBookingRequest {
    @NotNull @Positive private Long parkingWindowId;

    @NotBlank
    @Size(max = 100)
    private String pilgrimName;

    @NotNull
    @Pattern(regexp = "\\d{10,15}", message = ErrorCode.PHONE_FORMAT)
    private String phoneNumber;

    @NotEmpty
    private List<
                    @NotBlank @Size(max = 20)
                    @Pattern(
                            regexp = "[ -]*[A-Za-z0-9][A-Za-z0-9 -]*",
                            message = ErrorCode.VEHICLE_FORMAT)
                    String>
            vehicleRegistrationNumbers;
}
