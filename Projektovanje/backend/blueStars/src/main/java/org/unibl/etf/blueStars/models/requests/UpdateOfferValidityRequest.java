package org.unibl.etf.blueStars.models.requests;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record UpdateOfferValidityRequest(@NotNull @Future Instant validUntil) {
}
