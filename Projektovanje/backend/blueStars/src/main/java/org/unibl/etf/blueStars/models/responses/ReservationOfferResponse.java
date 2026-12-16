package org.unibl.etf.blueStars.models.responses;

import org.unibl.etf.blueStars.models.enums.BookingSource;
import org.unibl.etf.blueStars.models.enums.ReservationOfferStatus;

import java.time.Instant;
import java.util.List;

public record ReservationOfferResponse(
        Integer offerId,
        String offerCode,
        ReservationOfferStatus status,
        boolean lapsed,
        String guestName,
        String guestEmail,
        String guestPhone,
        BookingSource bookingSource,
        Instant validUntil,
        String note,
        String closeReason,
        Integer acceptedOptionId,
        Integer reservationId,
        String confirmationCode,
        List<ReservationOfferOptionResponse> options,
        GuestEmailResponse lastEmail,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
}
