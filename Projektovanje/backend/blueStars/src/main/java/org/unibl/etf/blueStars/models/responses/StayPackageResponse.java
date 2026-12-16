package org.unibl.etf.blueStars.models.responses;

import java.math.BigDecimal;

public record StayPackageResponse(Integer stayPackageId, String name, String description, BigDecimal price) {
}
