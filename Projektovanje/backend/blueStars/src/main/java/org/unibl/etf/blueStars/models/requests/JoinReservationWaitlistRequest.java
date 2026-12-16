package org.unibl.etf.blueStars.models.requests;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record JoinReservationWaitlistRequest(
        @NotNull @FutureOrPresent LocalDate checkInDate,
        @NotNull @Future LocalDate checkOutDate,
        @NotNull @Positive @Max(100) Integer adultCount,
        @NotNull @PositiveOrZero @Max(100) Integer childCount,
        @NotBlank @Size(max = 120) String contactName,
        @Size(max = 40) String phone,
        @Email @Size(max = 160) String email,
        @Size(max = 300) String note
) {
}
