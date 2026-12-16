package org.unibl.etf.blueStars.models.responses;

import org.unibl.etf.blueStars.models.enums.BoardType;
import java.math.BigDecimal;

public record RatePlanResponse(
        Integer ratePlanId, String name, BoardType boardType, BigDecimal boardSupplementPerNight,
        Integer cancellationPolicyId, String cancellationPolicyName
) {
    public static RatePlanResponse from(org.unibl.etf.blueStars.models.entities.RatePlan plan) {
        var policy = plan.getCancellationPolicy();
        return new RatePlanResponse(plan.getRatePlanId(), plan.getName(), plan.getBoardType(),
                plan.getBoardSupplementPerNight(), policy == null ? null : policy.getCancellationPolicyId(),
                policy == null ? null : policy.getName());
    }
}
