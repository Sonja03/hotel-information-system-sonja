package org.unibl.etf.blueStars.models.responses;

import org.unibl.etf.blueStars.models.enums.ReservationStatus;
import org.unibl.etf.blueStars.models.entities.BookingContact;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record ReservationDetailsResponse(
        Integer reservationId,
        Integer apartmentId,
        String apartmentName,
        LocalDate checkInDate,
        LocalDate checkOutDate,
        long nights,
        Integer guestCount,
        Integer adultCount,
        Integer childCount,
        String confirmationCode,
        BigDecimal nightlyRate,
        BigDecimal totalPrice,
        String note,
        ReservationStatus status,
        Integer createdByUserId,
        Integer checkInClaimedByUserId,
        Instant checkInClaimedAt,
        Integer checkedInByUserId,
        Instant checkedInAt,
        Integer checkedOutByUserId,
        Instant checkedOutAt,
        Long version,
        Instant createdAt,
        Instant updatedAt,
        BookingContact contact,
        Instant depositDueAt
) {
}
