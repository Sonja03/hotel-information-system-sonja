package org.unibl.etf.blueStars.models.responses;

import java.util.List;

public record BookingCatalogResponse(
        List<RatePlanResponse> ratePlans,
        List<StayPackageResponse> stayPackages,
        List<ExtraServiceResponse> extraServices,
        List<CancellationPolicyResponse> cancellationPolicies
) {
}
