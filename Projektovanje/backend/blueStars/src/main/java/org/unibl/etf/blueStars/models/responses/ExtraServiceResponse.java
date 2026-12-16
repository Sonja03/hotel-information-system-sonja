package org.unibl.etf.blueStars.models.responses;

import org.unibl.etf.blueStars.models.enums.PricingUnit;
import java.math.BigDecimal;

public record ExtraServiceResponse(
        Integer extraServiceId, String name, String description, BigDecimal price, PricingUnit pricingUnit
) {
}
