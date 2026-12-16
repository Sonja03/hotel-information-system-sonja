package org.unibl.etf.blueStars.models.requests;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;

/**
 * Converts one option into a reservation. The stored price must still be valid.
 *
 * @param depositDueAt optional new deposit deadline; the default is 24 hours from acceptance
 */
public record AcceptOfferRequest(@NotNull Integer optionId, Instant depositDueAt) {
}
