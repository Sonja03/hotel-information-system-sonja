package org.unibl.etf.blueStars.models.responses;

import org.unibl.etf.blueStars.models.enums.PricingUnit;

import java.math.BigDecimal;

public record ReservationExtraServiceResponse(
        Long reservationExtraServiceId,
        String serviceName,
        PricingUnit pricingUnit,
        BigDecimal unitPrice,
        Integer quantity,
        BigDecimal total
) {
}
