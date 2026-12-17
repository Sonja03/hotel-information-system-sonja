package org.unibl.etf.blueStars.services;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.exceptions.DomainConflictException;
import org.unibl.etf.blueStars.models.entities.*;
import org.unibl.etf.blueStars.models.requests.CatalogRequests;
import org.unibl.etf.blueStars.models.responses.CatalogItems;
import org.unibl.etf.blueStars.repositories.*;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Manager maintenance of tariffs, packages, extra services, promotions and vouchers.
 * Items are deactivated, never deleted, because reservations refer to them; a
 * reservation keeps the names and prices copied onto it when it was made.
 */
@Service
@RequiredArgsConstructor
public class CatalogAdminService {
    private final RatePlanRepository ratePlanRepository;
    private final StayPackageRepository stayPackageRepository;
    private final ExtraServiceRepository extraServiceRepository;
    private final PromotionRepository promotionRepository;
    private final VoucherRepository voucherRepository;
    private final CancellationPolicyRepository cancellationPolicyRepository;

    @Transactional(readOnly = true)
    public List<CatalogItems.RatePlan> ratePlans() {
        return ratePlanRepository.findAll(Sort.by("name")).stream().map(CatalogItems.RatePlan::from).toList();
    }

    @Transactional
    public CatalogItems.RatePlan saveRatePlan(Integer id, CatalogRequests.RatePlan request) {
        RatePlan plan = id == null ? new RatePlan() : ratePlanRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Rate plan not found."));
        CancellationPolicy policy = null;
        if (request.cancellationPolicyId() != null) {
            policy = cancellationPolicyRepository.findById(request.cancellationPolicyId())
                    .orElseThrow(() -> new EntityNotFoundException("Cancellation policy not found."));
            if (!policy.isActive()) {
                throw new DomainConflictException("An inactive cancellation policy cannot be assigned.");
            }
        }
        unique(ratePlanRepository.findAll(), RatePlan::getName, RatePlan::getRatePlanId, id, request.name(), "A tariff with this name");
        plan.setName(request.name().trim());
        plan.setBoardType(request.boardType());
        plan.setBoardSupplementPerNight(request.boardSupplementPerNight());
        plan.setCancellationPolicy(policy);
        plan.setActive(request.active());
        if (!request.active() && ratePlanRepository.findByActiveTrueOrderByNameAsc().stream()
                .allMatch(other -> other.getRatePlanId().equals(plan.getRatePlanId()))) {
            throw new DomainConflictException("At least one tariff must stay active.");
        }
        return CatalogItems.RatePlan.from(save(() -> ratePlanRepository.saveAndFlush(plan), "A tariff with this name"));
    }

    @Transactional(readOnly = true)
    public List<CatalogItems.StayPackage> stayPackages() {
        return stayPackageRepository.findAll(Sort.by("name")).stream().map(CatalogItems.StayPackage::from).toList();
    }

    @Transactional
    public CatalogItems.StayPackage saveStayPackage(Integer id, CatalogRequests.StayPackage request) {
        StayPackage item = id == null ? new StayPackage() : stayPackageRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Stay package not found."));
        unique(stayPackageRepository.findAll(), StayPackage::getName, StayPackage::getStayPackageId, id, request.name(), "A package with this name");
        item.setName(request.name().trim());
        item.setDescription(blankToNull(request.description()));
        item.setPrice(request.price());
        item.setActive(request.active());
        return CatalogItems.StayPackage.from(save(() -> stayPackageRepository.saveAndFlush(item), "A package with this name"));
    }

    @Transactional(readOnly = true)
    public List<CatalogItems.ExtraService> extraServices() {
        return extraServiceRepository.findAll(Sort.by("name")).stream().map(CatalogItems.ExtraService::from).toList();
    }

    @Transactional
    public CatalogItems.ExtraService saveExtraService(Integer id, CatalogRequests.ExtraService request) {
        ExtraService item = id == null ? new ExtraService() : extraServiceRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Extra service not found."));
        unique(extraServiceRepository.findAll(), ExtraService::getName, ExtraService::getExtraServiceId, id, request.name(), "A service with this name");
        item.setName(request.name().trim());
        item.setDescription(blankToNull(request.description()));
        item.setPrice(request.price());
        item.setPricingUnit(request.pricingUnit());
        item.setActive(request.active());
        return CatalogItems.ExtraService.from(save(() -> extraServiceRepository.saveAndFlush(item), "A service with this name"));
    }

    @Transactional(readOnly = true)
    public List<CatalogItems.Promotion> promotions() {
        return promotionRepository.findAll(Sort.by("code")).stream().map(CatalogItems.Promotion::from).toList();
    }

    @Transactional
    public CatalogItems.Promotion savePromotion(Integer id, CatalogRequests.Promotion request) {
        Promotion item = id == null ? new Promotion() : promotionRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Promotion not found."));
        unique(promotionRepository.findAll(), Promotion::getCode, Promotion::getPromotionId, id, request.code(), "A promotion with this code");
        item.setCode(request.code().trim().toUpperCase(Locale.ROOT));
        item.setDiscountType(request.discountType());
        item.setValue(request.value());
        item.setActive(request.active());
        return CatalogItems.Promotion.from(save(() -> promotionRepository.saveAndFlush(item), "A promotion with this code"));
    }

    @Transactional(readOnly = true)
    public List<CatalogItems.Voucher> vouchers() {
        return voucherRepository.findAll(Sort.by("code")).stream().map(CatalogItems.Voucher::from).toList();
    }

    @Transactional
    public CatalogItems.Voucher saveVoucher(Integer id, CatalogRequests.Voucher request) {
        // Lock first: reception locks this row while redeeming, so after the lock the redemption
        // read here is current and cannot be overwritten from a stale copy.
        Voucher item = id == null ? new Voucher() : voucherRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new EntityNotFoundException("Voucher not found."));
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (voucherRepository.existsOtherWithCode(code, id)) {
            throw new DomainConflictException("A voucher with this code already exists.");
        }
        if (item.getRedeemedReservation() != null
                && (item.getAmount().compareTo(request.amount()) != 0 || !item.getCode().equalsIgnoreCase(code))) {
            throw new DomainConflictException("A used voucher keeps its code and amount; it can only be deactivated.");
        }
        item.setCode(code);
        item.setAmount(request.amount());
        item.setActive(request.active());
        return CatalogItems.Voucher.from(save(() -> voucherRepository.saveAndFlush(item), "A voucher with this code"));
    }

    private static <T> T save(Supplier<T> action, String duplicate) {
        try {
            return action.get();
        } catch (DataIntegrityViolationException ex) {
            throw new DomainConflictException(duplicate + " already exists.");
        }
    }

    /** Checked before writing, so a duplicate is a clean 409 instead of an aborted transaction. */
    private static <T> void unique(List<T> items, java.util.function.Function<T, String> name,
                                   java.util.function.Function<T, Integer> key, Integer id, String value, String label) {
        String wanted = value.trim();
        if (items.stream().anyMatch(item -> !key.apply(item).equals(id) && name.apply(item).equalsIgnoreCase(wanted))) {
            throw new DomainConflictException(label + " already exists.");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
