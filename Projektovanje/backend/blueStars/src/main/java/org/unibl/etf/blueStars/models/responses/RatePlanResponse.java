package org.unibl.etf.blueStars.models.responses;

import org.unibl.etf.blueStars.models.enums.BoardType;
import java.math.BigDecimal;

public record RatePlanResponse(
        Integer ratePlanId, String name, BoardType boardType, BigDecimal boardSupplementPerNight
) {
}
