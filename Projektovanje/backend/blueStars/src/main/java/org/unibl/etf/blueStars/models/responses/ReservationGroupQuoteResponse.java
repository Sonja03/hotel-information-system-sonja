package org.unibl.etf.blueStars.models.responses;

import java.math.BigDecimal;
import java.util.List;

public record ReservationGroupQuoteResponse(
        Integer groupId,
        List<RoomQuote> rooms,
        BigDecimal totalDue,
        boolean allAvailable
) {
    public record RoomQuote(Integer apartmentId, String apartmentName, boolean available,
                            ReservationPricingResponse pricing, String problem) {
    }
}
