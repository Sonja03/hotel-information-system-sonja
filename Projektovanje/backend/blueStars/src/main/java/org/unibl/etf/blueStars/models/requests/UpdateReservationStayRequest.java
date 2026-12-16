package org.unibl.etf.blueStars.models.requests;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record UpdateReservationStayRequest(
        @NotNull LocalDate checkOutDate,
        LocalDate checkInDate,
        @Positive Integer apartmentId,
        @Size(max = 150) String reason,
        Long expectedVersion
) {
    public UpdateReservationStayRequest(LocalDate checkOutDate) {
        this(checkOutDate, null, null, null, null);
    }
}
