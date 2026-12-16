package org.unibl.etf.blueStars.models.requests;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.unibl.etf.blueStars.models.enums.BookingSource;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record CreateReservationGroupRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 120) String contactName,
        @Size(max = 40) String contactPhone,
        @Email @Size(max = 160) String contactEmail,
        BookingSource bookingSource,
        @NotNull @FutureOrPresent LocalDate checkInDate,
        @NotNull @Future LocalDate checkOutDate,
        Instant blockExpiresAt,
        @Size(max = 300) String note,
        @NotEmpty @Size(max = 30) List<@Valid GroupRoomRequest> rooms
) {
    @AssertTrue(message = "Enter a phone number or an e-mail address for the group contact.")
    public boolean isContactReachable() {
        return (contactPhone != null && !contactPhone.isBlank()) || (contactEmail != null && !contactEmail.isBlank());
    }
}
