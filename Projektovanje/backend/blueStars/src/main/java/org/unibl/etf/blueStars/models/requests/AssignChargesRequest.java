package org.unibl.etf.blueStars.models.requests;

import jakarta.validation.constraints.NotNull;
import org.unibl.etf.blueStars.models.enums.ChargeCategory;

import java.util.Map;

/** Payer for each charge category; a category left out is billed to the primary payer. */
public record AssignChargesRequest(@NotNull Map<ChargeCategory, Integer> assignments) {
}
