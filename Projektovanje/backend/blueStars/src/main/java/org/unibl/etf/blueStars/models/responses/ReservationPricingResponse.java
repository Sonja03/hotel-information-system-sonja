package org.unibl.etf.blueStars.models.responses;

import org.unibl.etf.blueStars.models.enums.BoardType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ReservationPricingResponse(
        Integer reservationId,
        long nights,
        BigDecimal accommodationTotal,
        String ratePlanName,
        BoardType boardType,
        BigDecimal boardTotal,
        String packageName,
        BigDecimal packageTotal,
        List<ReservationExtraServiceResponse> extraServices,
        BigDecimal extrasTotal,
        String promotionCode,
        BigDecimal promotionDiscount,
        String voucherCode,
        BigDecimal voucherAmount,
        BigDecimal totalDue,
        BigDecimal depositRequired,
        Instant depositDueAt
) {
}
