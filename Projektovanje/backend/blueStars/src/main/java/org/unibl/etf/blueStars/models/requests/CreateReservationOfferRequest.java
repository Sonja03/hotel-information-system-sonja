package org.unibl.etf.blueStars.models.requests;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.unibl.etf.blueStars.models.enums.BookingSource;

import java.time.Instant;
import java.util.List;

public record CreateReservationOfferRequest(
        @NotBlank @Size(max = 120) String guestName,
        @Email @Size(max = 160) String guestEmail,
        @Size(max = 40) String guestPhone,
        BookingSource bookingSource,
        @NotNull @Future Instant validUntil,
        @Size(max = 300) String note,
        @NotEmpty @Size(max = 10) List<@Valid OfferOptionRequest> options
) {
    @AssertTrue(message = "Enter the guest's e-mail address or phone number.")
    public boolean isContactReachable() {
        return (guestEmail != null && !guestEmail.isBlank()) || (guestPhone != null && !guestPhone.isBlank());
    }
}
