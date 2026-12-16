package org.unibl.etf.blueStars.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.models.entities.Reservation;
import org.unibl.etf.blueStars.models.entities.ReservationExtraService;
import org.unibl.etf.blueStars.models.enums.PricingUnit;
import org.unibl.etf.blueStars.models.responses.ReservationExtraServiceResponse;
import org.unibl.etf.blueStars.models.responses.ReservationPricingResponse;
import org.unibl.etf.blueStars.repositories.ReservationExtraServiceRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ReservationPricingService {
    private final ReservationExtraServiceRepository reservationExtraServiceRepository;

    @Transactional(readOnly = true)
    public ReservationPricingResponse pricing(Reservation reservation) {
        return pricing(reservation, ChronoUnit.DAYS.between(reservation.getCheckInDate(), reservation.getCheckOutDate()));
    }

    @Transactional(readOnly = true)
    public BigDecimal totalDueForStay(Reservation reservation, LocalDate checkInDate, LocalDate checkOutDate) {
        if (checkInDate == null || checkOutDate == null || !checkInDate.isBefore(checkOutDate)) {
            throw new IllegalArgumentException("Check-in date must be before check-out date.");
        }
        return pricing(reservation, ChronoUnit.DAYS.between(checkInDate, checkOutDate)).totalDue();
    }

    private ReservationPricingResponse pricing(Reservation reservation, long nights) {
        return calculate(reservation, nights, reservationExtraServiceRepository
                .findByReservationReservationIdOrderByReservationExtraServiceIdAsc(reservation.getReservationId()));
    }

    ReservationPricingResponse calculate(Reservation reservation, List<ReservationExtraService> services) {
        long nights = ChronoUnit.DAYS.between(reservation.getCheckInDate(), reservation.getCheckOutDate());
        return calculate(reservation, nights, services);
    }

    private ReservationPricingResponse calculate(Reservation reservation, long nights, List<ReservationExtraService> services) {
        BigDecimal accommodation = money(reservation.getNightlyRate().multiply(BigDecimal.valueOf(nights)));
        BigDecimal board = money(reservation.getBoardSupplementPerNight().multiply(BigDecimal.valueOf(nights)));
        List<ReservationExtraServiceResponse> extras = services.stream()
                .map(service -> toExtraResponse(service, nights))
                .toList();
        BigDecimal extrasTotal = money(extras.stream()
                .map(ReservationExtraServiceResponse::total)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        BigDecimal total = money(accommodation.add(board)
                .add(zero(reservation.getPackagePrice()))
                .add(extrasTotal)
                .subtract(zero(reservation.getPromotionDiscount()))
                .subtract(zero(reservation.getVoucherAmount())));
        return new ReservationPricingResponse(
                reservation.getReservationId(), nights, accommodation, reservation.getRatePlanName(),
                reservation.getBoardType(), board, reservation.getPackageName(), zero(reservation.getPackagePrice()),
                extras, extrasTotal, reservation.getPromotionCode(), zero(reservation.getPromotionDiscount()),
                reservation.getVoucherCode(), zero(reservation.getVoucherAmount()), total,
                zero(reservation.getDepositRequired()), reservation.getDepositDueAt());
    }

    public BigDecimal totalDue(Reservation reservation) {
        return pricing(reservation).totalDue();
    }

    private static ReservationExtraServiceResponse toExtraResponse(ReservationExtraService service, long nights) {
        BigDecimal multiplier = service.getPricingUnit() == PricingUnit.PER_NIGHT
                ? BigDecimal.valueOf(nights) : BigDecimal.ONE;
        BigDecimal total = money(service.getUnitPrice()
                .multiply(BigDecimal.valueOf(service.getQuantity()))
                .multiply(multiplier));
        return new ReservationExtraServiceResponse(
                service.getReservationExtraServiceId(), service.getServiceName(), service.getPricingUnit(),
                service.getUnitPrice(), service.getQuantity(), total);
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
