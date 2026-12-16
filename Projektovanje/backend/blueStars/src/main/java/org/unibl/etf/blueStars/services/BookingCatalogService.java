package org.unibl.etf.blueStars.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.models.responses.BookingCatalogResponse;
import org.unibl.etf.blueStars.models.responses.CancellationPolicyResponse;
import org.unibl.etf.blueStars.models.responses.ExtraServiceResponse;
import org.unibl.etf.blueStars.models.responses.RatePlanResponse;
import org.unibl.etf.blueStars.models.responses.StayPackageResponse;
import org.unibl.etf.blueStars.repositories.ExtraServiceRepository;
import org.unibl.etf.blueStars.repositories.RatePlanRepository;
import org.unibl.etf.blueStars.repositories.StayPackageRepository;

@Service
@RequiredArgsConstructor
public class BookingCatalogService {
    private final RatePlanRepository ratePlanRepository;
    private final StayPackageRepository stayPackageRepository;
    private final ExtraServiceRepository extraServiceRepository;
    private final org.unibl.etf.blueStars.repositories.CancellationPolicyRepository cancellationPolicyRepository;

    @Transactional(readOnly = true)
    public BookingCatalogResponse activeCatalog() {
        return new BookingCatalogResponse(
                ratePlanRepository.findByActiveTrueOrderByNameAsc().stream()
                        .map(RatePlanResponse::from).toList(),
                stayPackageRepository.findByActiveTrueOrderByNameAsc().stream()
                        .map(item -> new StayPackageResponse(item.getStayPackageId(), item.getName(),
                                item.getDescription(), item.getPrice())).toList(),
                extraServiceRepository.findByActiveTrueOrderByNameAsc().stream()
                        .map(item -> new ExtraServiceResponse(item.getExtraServiceId(), item.getName(),
                                item.getDescription(), item.getPrice(), item.getPricingUnit())).toList(),
                cancellationPolicyRepository.findByActiveTrueOrderByNameAsc().stream()
                        .map(CancellationPolicyResponse::from).toList());
    }
}
