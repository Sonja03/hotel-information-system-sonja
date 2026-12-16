package org.unibl.etf.blueStars.models.requests;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

public record GroupRoomRequest(
        @NotNull Integer apartmentId,
        @NotNull @Positive Integer adultCount,
        @NotNull @PositiveOrZero Integer childCount,
        @NotNull Integer ratePlanId,
        Integer stayPackageId
) {
}
