package org.unibl.etf.blueStars.controllers;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.unibl.etf.blueStars.configs.OpenApiConfig;
import org.unibl.etf.blueStars.models.requests.CatalogRequests;
import org.unibl.etf.blueStars.models.responses.CatalogItems;
import org.unibl.etf.blueStars.services.CatalogAdminService;

import java.util.List;

/** Manager-only maintenance of the booking catalogue; reception reads it through /booking-catalog. */
@Validated
@RestController
@RequestMapping("/api/v1/catalog")
@RequiredArgsConstructor
@Tag(name = "Catalog administration")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class CatalogAdminController {
    private final CatalogAdminService catalog;

    @GetMapping("/rate-plans")
    public List<CatalogItems.RatePlan> ratePlans() {
        return catalog.ratePlans();
    }

    @PostMapping("/rate-plans")
    @ResponseStatus(HttpStatus.CREATED)
    public CatalogItems.RatePlan createRatePlan(@Valid @RequestBody CatalogRequests.RatePlan request) {
        return catalog.saveRatePlan(null, request);
    }

    @PutMapping("/rate-plans/{id}")
    public CatalogItems.RatePlan updateRatePlan(@PathVariable Integer id, @Valid @RequestBody CatalogRequests.RatePlan request) {
        return catalog.saveRatePlan(id, request);
    }

    @GetMapping("/stay-packages")
    public List<CatalogItems.StayPackage> stayPackages() {
        return catalog.stayPackages();
    }

    @PostMapping("/stay-packages")
    @ResponseStatus(HttpStatus.CREATED)
    public CatalogItems.StayPackage createStayPackage(@Valid @RequestBody CatalogRequests.StayPackage request) {
        return catalog.saveStayPackage(null, request);
    }

    @PutMapping("/stay-packages/{id}")
    public CatalogItems.StayPackage updateStayPackage(@PathVariable Integer id, @Valid @RequestBody CatalogRequests.StayPackage request) {
        return catalog.saveStayPackage(id, request);
    }

    @GetMapping("/extra-services")
    public List<CatalogItems.ExtraService> extraServices() {
        return catalog.extraServices();
    }

    @PostMapping("/extra-services")
    @ResponseStatus(HttpStatus.CREATED)
    public CatalogItems.ExtraService createExtraService(@Valid @RequestBody CatalogRequests.ExtraService request) {
        return catalog.saveExtraService(null, request);
    }

    @PutMapping("/extra-services/{id}")
    public CatalogItems.ExtraService updateExtraService(@PathVariable Integer id, @Valid @RequestBody CatalogRequests.ExtraService request) {
        return catalog.saveExtraService(id, request);
    }

    @GetMapping("/promotions")
    public List<CatalogItems.Promotion> promotions() {
        return catalog.promotions();
    }

    @PostMapping("/promotions")
    @ResponseStatus(HttpStatus.CREATED)
    public CatalogItems.Promotion createPromotion(@Valid @RequestBody CatalogRequests.Promotion request) {
        return catalog.savePromotion(null, request);
    }

    @PutMapping("/promotions/{id}")
    public CatalogItems.Promotion updatePromotion(@PathVariable Integer id, @Valid @RequestBody CatalogRequests.Promotion request) {
        return catalog.savePromotion(id, request);
    }

    @GetMapping("/vouchers")
    public List<CatalogItems.Voucher> vouchers() {
        return catalog.vouchers();
    }

    @PostMapping("/vouchers")
    @ResponseStatus(HttpStatus.CREATED)
    public CatalogItems.Voucher createVoucher(@Valid @RequestBody CatalogRequests.Voucher request) {
        return catalog.saveVoucher(null, request);
    }

    @PutMapping("/vouchers/{id}")
    public CatalogItems.Voucher updateVoucher(@PathVariable Integer id, @Valid @RequestBody CatalogRequests.Voucher request) {
        return catalog.saveVoucher(id, request);
    }
}
