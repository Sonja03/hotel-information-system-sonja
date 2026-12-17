package org.unibl.etf.blueStars.repositories;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.models.enums.BoardType;
import org.unibl.etf.blueStars.models.enums.DiscountType;
import org.unibl.etf.blueStars.models.enums.PricingUnit;
import org.unibl.etf.blueStars.models.requests.CatalogRequests;
import org.unibl.etf.blueStars.services.BookingCatalogService;
import org.unibl.etf.blueStars.services.CatalogAdminService;
import org.unibl.etf.blueStars.services.interfaces.S3Service;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Manager edits of the booking catalogue and what reception then sees. */
@SpringBootTest
@Transactional
class B23CatalogAdminIntegrationTest {
    @Autowired CatalogAdminService catalog;
    @Autowired BookingCatalogService bookingCatalog;
    @Autowired VoucherRepository vouchers;
    @Autowired ReservationRepository reservations;

    @MockitoBean S3Service storage;

    @Test
    void createsEditsAndDeactivatesItemsAndHidesInactiveOnesFromReception() {
        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        var extra = catalog.saveExtraService(null, new CatalogRequests.ExtraService("Parking " + suffix, " ",
                new BigDecimal("10.00"), PricingUnit.PER_NIGHT, true));
        assertThat(extra.description()).isNull();
        var pkg = catalog.saveStayPackage(null, new CatalogRequests.StayPackage("Wellness " + suffix, "Spa",
                new BigDecimal("60.00"), true));
        var plan = catalog.saveRatePlan(null, new CatalogRequests.RatePlan("Plan " + suffix,
                BoardType.HALF_BOARD, new BigDecimal("25.00"), null, true));
        var promo = catalog.savePromotion(null, new CatalogRequests.Promotion("zima" + suffix,
                DiscountType.PERCENT, new BigDecimal("15.00"), true));
        assertThat(promo.code()).isEqualTo("ZIMA" + suffix);

        var visible = bookingCatalog.activeCatalog();
        assertThat(visible.toString()).contains("Parking " + suffix, "Wellness " + suffix, "Plan " + suffix);

        catalog.saveExtraService(extra.extraServiceId(), new CatalogRequests.ExtraService("Parking " + suffix,
                null, new BigDecimal("12.00"), PricingUnit.PER_STAY, false));
        catalog.saveStayPackage(pkg.stayPackageId(), new CatalogRequests.StayPackage("Wellness " + suffix, "Spa",
                new BigDecimal("60.00"), false));
        catalog.saveRatePlan(plan.ratePlanId(), new CatalogRequests.RatePlan("Plan " + suffix,
                BoardType.HALF_BOARD, new BigDecimal("25.00"), null, false));
        assertThat(bookingCatalog.activeCatalog().toString()).doesNotContain("Parking " + suffix, "Wellness " + suffix,
                "Plan " + suffix);
        assertThat(catalog.extraServices()).anySatisfy(item -> {
            assertThat(item.name()).isEqualTo("Parking " + suffix);
            assertThat(item.active()).isFalse();
            assertThat(item.price()).isEqualByComparingTo("12.00");
            assertThat(item.pricingUnit()).isEqualTo(PricingUnit.PER_STAY);
        });
    }

    @Test
    void rejectsDuplicatesInvalidPercentAndChangesToUsedVouchers() {
        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        catalog.saveStayPackage(null, new CatalogRequests.StayPackage("Dup " + suffix, null, BigDecimal.TEN, true));
        assertThatThrownBy(() -> catalog.saveStayPackage(null, new CatalogRequests.StayPackage("Dup " + suffix,
                null, BigDecimal.ONE, true))).hasMessageContaining("already exists");

        var voucher = catalog.saveVoucher(null, new CatalogRequests.Voucher("v" + suffix, new BigDecimal("50.00"), true));
        assertThatThrownBy(() -> catalog.saveVoucher(null, new CatalogRequests.Voucher("V" + suffix,
                BigDecimal.TEN, true))).hasMessageContaining("already exists");

        var reservation = reservations.findAll().stream().findFirst();
        if (reservation.isPresent()) {
            var entity = vouchers.findById(voucher.voucherId()).orElseThrow();
            entity.setRedeemedReservation(reservation.get());
            vouchers.saveAndFlush(entity);
            assertThatThrownBy(() -> catalog.saveVoucher(voucher.voucherId(), new CatalogRequests.Voucher(
                    "V" + suffix, new BigDecimal("70.00"), true))).hasMessageContaining("used voucher");
            var deactivated = catalog.saveVoucher(voucher.voucherId(), new CatalogRequests.Voucher("V" + suffix,
                    new BigDecimal("50.00"), false));
            assertThat(deactivated.active()).isFalse();
            assertThat(deactivated.redeemedReservationId()).isEqualTo(reservation.get().getReservationId());
        }
    }
}
