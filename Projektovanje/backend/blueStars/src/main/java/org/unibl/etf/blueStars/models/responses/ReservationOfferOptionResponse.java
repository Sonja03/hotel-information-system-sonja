package org.unibl.etf.blueStars.models.responses;

import org.unibl.etf.blueStars.models.requests.CreateReservationRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record ReservationOfferOptionResponse(
        Integer optionId,
        Integer optionNumber,
        String label,
        Integer apartmentId,
        String apartmentName,
        String apartmentTypeName,
        LocalDate checkInDate,
        LocalDate checkOutDate,
        long nights,
        Integer adultCount,
        Integer childCount,
        BigDecimal quotedTotal,
        BigDecimal quotedDeposit,
        ReservationPricingResponse pricing,
        CreateReservationRequest booking,
        Instant createdAt,
        boolean arrivalPassed
) {
}
