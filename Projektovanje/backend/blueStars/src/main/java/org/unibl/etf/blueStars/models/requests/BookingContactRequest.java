package org.unibl.etf.blueStars.models.requests;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.unibl.etf.blueStars.models.enums.BookingSource;

import java.time.LocalTime;

public record BookingContactRequest(
        @NotNull BookingSource source,
        @NotBlank @Size(max = 120) String holderName,
        @Size(max = 40) String phone,
        @Email @Size(max = 160) String email,
        @Size(max = 120) String payerName,
        @Size(max = 80) String externalReference,
        LocalTime expectedArrival,
        LocalTime expectedDeparture,
        @Size(max = 300) String specialRequests,
        @Size(max = 150) String rateOverrideReason
) {
    @JsonIgnore
    @AssertTrue(message = "Enter at least one contact method unless the guest is already at reception.")
    public boolean isContactReachable() {
        return source == BookingSource.WALK_IN || present(phone) || present(email);
    }

    @JsonIgnore
    @AssertTrue(message = "Enter the external reservation reference for Booking.com or Expedia.")
    public boolean isExternalReferenceProvided() {
        return (source != BookingSource.BOOKING_COM && source != BookingSource.EXPEDIA) || present(externalReference);
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }
}
