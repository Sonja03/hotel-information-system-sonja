package org.unibl.etf.blueStars.models.requests;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ExtraServiceSelectionRequest(
        @NotNull Integer extraServiceId,
        @NotNull @Positive Integer quantity
) {
}
