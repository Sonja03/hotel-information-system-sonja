package org.unibl.etf.blueStars.models.responses;

import org.unibl.etf.blueStars.models.entities.CancellationPolicy;

import java.math.BigDecimal;

public record CancellationPolicyResponse(
        Integer cancellationPolicyId,
        String name,
        String description,
        Integer freeCancellationDays,
        BigDecimal lateCancellationPercent,
        BigDecimal noShowPercent,
        boolean nonRefundable,
        boolean defaultPolicy,
        boolean active
) {
    public static CancellationPolicyResponse from(CancellationPolicy policy) {
        return new CancellationPolicyResponse(policy.getCancellationPolicyId(), policy.getName(),
                policy.getDescription(), policy.getFreeCancellationDays(), policy.getLateCancellationPercent(),
                policy.getNoShowPercent(), policy.isNonRefundable(), policy.isDefaultPolicy(), policy.isActive());
    }
}
