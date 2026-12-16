package org.unibl.etf.blueStars.services;

import org.junit.jupiter.api.Test;
import org.unibl.etf.blueStars.models.entities.Reservation;
import org.unibl.etf.blueStars.models.entities.ReservationExtraService;
import org.unibl.etf.blueStars.models.enums.BoardType;
import org.unibl.etf.blueStars.models.enums.PricingUnit;
import org.unibl.etf.blueStars.repositories.ReservationExtraServiceRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReservationPricingServiceTest {

    @Test
    void pricesAccommodationBoardPackageExtrasAndDiscountsFromSnapshots() {
        ReservationExtraServiceRepository extras = mock(ReservationExtraServiceRepository.class);
        ReservationPricingService pricingService = new ReservationPricingService(extras);
        Reservation reservation = reservation();

        when(extras.findByReservationReservationIdOrderByReservationExtraServiceIdAsc(17))
                .thenReturn(List.of(
                        extra(1L, "Parking", PricingUnit.PER_NIGHT, "10.00", 1),
                        extra(2L, "Kasni check-out", PricingUnit.PER_STAY, "25.00", 2)
                ));

        var pricing = pricingService.pricing(reservation);

        assertThat(pricing.accommodationTotal()).isEqualByComparingTo("300.00");
        assertThat(pricing.boardTotal()).isEqualByComparingTo("45.00");
        assertThat(pricing.extrasTotal()).isEqualByComparingTo("80.00");
        assertThat(pricing.totalDue()).isEqualByComparingTo("435.00");
        assertThat(pricing.depositRequired()).isEqualByComparingTo("100.00");
        assertThat(pricing.extraServices()).extracting("total")
                .containsExactly(new BigDecimal("30.00"), new BigDecimal("50.00"));
    }

    private static Reservation reservation() {
        Reservation reservation = new Reservation();
        reservation.setReservationId(17);
        reservation.setCheckInDate(LocalDate.of(2027, 6, 10));
        reservation.setCheckOutDate(LocalDate.of(2027, 6, 13));
        reservation.setNightlyRate(new BigDecimal("100.00"));
        reservation.setRatePlanName("Noćenje s doručkom");
        reservation.setBoardType(BoardType.BED_AND_BREAKFAST);
        reservation.setBoardSupplementPerNight(new BigDecimal("15.00"));
        reservation.setPackageName("Vikend paket");
        reservation.setPackagePrice(new BigDecimal("60.00"));
        reservation.setPromotionCode("LJETO10");
        reservation.setPromotionDiscount(new BigDecimal("20.00"));
        reservation.setVoucherCode("POKLON30");
        reservation.setVoucherAmount(new BigDecimal("30.00"));
        reservation.setDepositRequired(new BigDecimal("100.00"));
        return reservation;
    }

    private static ReservationExtraService extra(
            Long id, String name, PricingUnit unit, String price, int quantity
    ) {
        ReservationExtraService extra = new ReservationExtraService();
        extra.setReservationExtraServiceId(id);
        extra.setServiceName(name);
        extra.setPricingUnit(unit);
        extra.setUnitPrice(new BigDecimal(price));
        extra.setQuantity(quantity);
        return extra;
    }
}
