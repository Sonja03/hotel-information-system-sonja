package org.unibl.etf.blueStars.models.responses;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public record ReservationWaitlistResponse(
        Integer id,
        LocalDate checkInDate,
        LocalDate checkOutDate,
        Integer adultCount,
        Integer childCount,
        String contactName,
        String phone,
        String email,
        String note,
        OffsetDateTime createdAt,
        OffsetDateTime closedAt,
        Integer reservationId
) {
}
