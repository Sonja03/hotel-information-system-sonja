package org.unibl.etf.blueStars.services;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.exceptions.DomainConflictException;
import org.unibl.etf.blueStars.models.entities.CancellationPolicy;
import org.unibl.etf.blueStars.models.entities.RatePlan;
import org.unibl.etf.blueStars.models.entities.Reservation;
import org.unibl.etf.blueStars.models.enums.ReservationStatus;
import org.unibl.etf.blueStars.models.responses.CancellationQuoteResponse;
import org.unibl.etf.blueStars.repositories.CancellationPolicyRepository;
import org.unibl.etf.blueStars.repositories.PaymentRepository;
import org.unibl.etf.blueStars.repositories.ReservationRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * Applies the cancellation terms stored on a reservation. The hotel keeps a
 * percentage of the reservation total; anything paid above it is refunded and
 * anything missing is a debt.
 */
@Service
@RequiredArgsConstructor
public class CancellationPenaltyService {
    private static final ZoneId HOTEL_ZONE = ZoneId.of("Europe/Sarajevo");
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final CancellationPolicyRepository policyRepository;
    private final ReservationRepository reservationRepository;
    private final PaymentRepository paymentRepository;
    private final ReservationPricingService pricingService;
    private final CancellationTermsFormatter termsFormatter;
    private final SplitBillingService splitBillingService;

    /** Copies the terms of the tariff (or the default terms) onto a new reservation. */
    public void snapshotTerms(Reservation reservation, RatePlan ratePlan) {
        CancellationPolicy policy = ratePlan.getCancellationPolicy() != null && ratePlan.getCancellationPolicy().isActive()
                ? ratePlan.getCancellationPolicy()
                : policyRepository.findFirstByDefaultPolicyTrueAndActiveTrue().orElse(null);
        if (policy == null) {
            return;
        }
        reservation.setCancellationPolicyName(policy.getName());
        reservation.setFreeCancellationDays(policy.getFreeCancellationDays());
        reservation.setLateCancellationPercent(policy.getLateCancellationPercent());
        reservation.setNoShowPercent(policy.getNoShowPercent());
        reservation.setNonRefundable(policy.isNonRefundable());
    }

    /** Fixes the penalty when a reservation is cancelled, marked as a no-show or expires. */
    public void applyOnClose(Reservation reservation, ReservationStatus closingStatus) {
        Penalty penalty = closingStatus == ReservationStatus.EXPIRED
                ? new Penalty(ZERO, ZERO, daysBefore(reservation))
                : compute(reservation, closingStatus, pricingService.totalDue(reservation));
        reservation.setPenaltyPercent(penalty.percent());
        reservation.setPenaltyAmount(penalty.amount());
        reservation.setClosedAt(java.time.Instant.now());
    }

    @Transactional(readOnly = true)
    public CancellationQuoteResponse quote(Integer reservationId, ReservationStatus closingStatus) {
        Reservation reservation = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new EntityNotFoundException("Reservation not found."));
        BigDecimal total = money(pricingService.totalDue(reservation));
        BigDecimal netPaid = money(paymentRepository.netPaid(reservationId));
        boolean settled = isClosed(reservation.getStatus());
        ReservationStatus status;
        Penalty penalty;
        if (settled) {
            status = reservation.getStatus();
            penalty = new Penalty(zero(reservation.getPenaltyPercent()), zero(reservation.getPenaltyAmount()),
                    daysBefore(reservation));
        } else {
            if (closingStatus != ReservationStatus.CANCELLED && closingStatus != ReservationStatus.NO_SHOW) {
                throw new IllegalArgumentException("Choose a cancellation or a no-show.");
            }
            if (reservation.getStatus() != ReservationStatus.CONFIRMED
                    && reservation.getStatus() != ReservationStatus.PENDING_DEPOSIT) {
                throw new DomainConflictException("Only a confirmed or pending-deposit reservation can be cancelled.");
            }
            status = closingStatus;
            penalty = compute(reservation, closingStatus, total);
        }
        // Shares follow the payers' charge categories; totals add up per payer so that
        // a refund owed to one payer never cancels out a debt of another.
        var split = settled ? splitBillingService.split(reservation)
                : splitBillingService.split(reservation, penalty.amount());
        java.util.List<CancellationQuoteResponse.PayerSettlement> payers = split.payers().stream()
                .map(line -> new CancellationQuoteResponse.PayerSettlement(line.payerId(), line.name(), line.primary(),
                        line.due(), line.paid(), line.paid().min(line.due()).max(ZERO),
                        line.balance().negate().max(ZERO), line.balance().max(ZERO)))
                .toList();
        BigDecimal retained = payers.stream().map(CancellationQuoteResponse.PayerSettlement::retainedAmount)
                .reduce(ZERO, BigDecimal::add);
        BigDecimal refundDue = payers.stream().map(CancellationQuoteResponse.PayerSettlement::refundDue)
                .reduce(ZERO, BigDecimal::add);
        BigDecimal debt = payers.stream().map(CancellationQuoteResponse.PayerSettlement::debt)
                .reduce(ZERO, BigDecimal::add);
        return new CancellationQuoteResponse(reservationId, status, settled, reservation.getCancellationPolicyName(),
                termsFormatter.describe(reservation), penalty.daysBeforeArrival(), penalty.amount().signum() == 0,
                penalty.percent(), total, penalty.amount(), netPaid, retained, refundDue, debt, payers);
    }

    Penalty compute(Reservation reservation, ReservationStatus closingStatus, BigDecimal total) {
        long days = daysBefore(reservation);
        if (reservation.getCancellationPolicyName() == null) {
            return new Penalty(ZERO, ZERO, days);
        }
        BigDecimal percent;
        if (closingStatus == ReservationStatus.NO_SHOW) {
            percent = reservation.getNoShowPercent();
        } else if (Boolean.TRUE.equals(reservation.getNonRefundable())
                || days < reservation.getFreeCancellationDays()) {
            percent = reservation.getLateCancellationPercent();
        } else {
            percent = BigDecimal.ZERO;
        }
        BigDecimal amount = money(total.multiply(percent).divide(HUNDRED, 2, RoundingMode.HALF_UP));
        return new Penalty(percent.setScale(2, RoundingMode.HALF_UP), amount, days);
    }

    private static long daysBefore(Reservation reservation) {
        return ChronoUnit.DAYS.between(LocalDate.now(HOTEL_ZONE), reservation.getCheckInDate());
    }

    static boolean isClosed(ReservationStatus status) {
        return status == ReservationStatus.CANCELLED || status == ReservationStatus.NO_SHOW
                || status == ReservationStatus.EXPIRED;
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? ZERO : money(value);
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    record Penalty(BigDecimal percent, BigDecimal amount, long daysBeforeArrival) {
    }
}
