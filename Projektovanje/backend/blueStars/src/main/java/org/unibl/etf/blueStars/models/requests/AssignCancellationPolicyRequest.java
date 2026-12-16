package org.unibl.etf.blueStars.models.requests;

/** Links a tariff to cancellation terms; {@code null} falls back to the default policy. */
public record AssignCancellationPolicyRequest(Integer cancellationPolicyId) {
}
