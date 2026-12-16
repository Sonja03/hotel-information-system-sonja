package org.unibl.etf.blueStars.models.requests;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** One priced alternative inside an offer, e.g. a different room type, board or package. */
public record OfferOptionRequest(
        @Size(max = 80) String label,
        @NotNull @Valid CreateReservationRequest booking
) {
}
