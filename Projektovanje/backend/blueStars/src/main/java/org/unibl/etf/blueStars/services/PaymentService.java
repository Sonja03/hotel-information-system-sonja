package org.unibl.etf.blueStars.services;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.exceptions.DomainConflictException;
import org.unibl.etf.blueStars.models.entities.AppUser;
import org.unibl.etf.blueStars.models.entities.Payment;
import org.unibl.etf.blueStars.models.entities.Reservation;
import org.unibl.etf.blueStars.models.entities.ReservationStatusHistory;
import org.unibl.etf.blueStars.models.enums.PaymentStatus;
import org.unibl.etf.blueStars.models.enums.PaymentType;
import org.unibl.etf.blueStars.models.enums.ReservationStatus;
import org.unibl.etf.blueStars.models.enums.AuditEvent;
import org.unibl.etf.blueStars.models.requests.CorrectPaymentRequest;
import org.unibl.etf.blueStars.models.requests.RecordPaymentRequest;
import org.unibl.etf.blueStars.models.requests.RefundPaymentRequest;
import org.unibl.etf.blueStars.models.requests.ReversePaymentRequest;
import org.unibl.etf.blueStars.models.responses.PaymentResponse;
import org.unibl.etf.blueStars.models.responses.PaymentSummaryResponse;
import org.unibl.etf.blueStars.repositories.AppUserRepository;
import org.unibl.etf.blueStars.repositories.DemoReceiptRepository;
import org.unibl.etf.blueStars.repositories.PaymentRepository;
import org.unibl.etf.blueStars.repositories.ReservationRepository;
import org.unibl.etf.blueStars.repositories.ReservationStatusHistoryRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PaymentService {
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final PaymentRepository paymentRepository;
    private final ReservationRepository reservationRepository;
    private final AppUserRepository appUserRepository;
    private final DemoReceiptRepository demoReceiptRepository;
    private final AuditLogService auditLogService;
    private final ReservationPricingService reservationPricingService;
    private final ReservationStatusHistoryRepository reservationStatusHistoryRepository;
    private final SplitBillingService splitBillingService;

    @Transactional(readOnly = true)
    public List<PaymentResponse> findAll(Integer reservationId) {
        requireReservation(reservationId);
        return paymentRepository.findByReservationReservationIdOrderByRecordedAtDescPaymentIdDesc(reservationId)
                .stream().map(PaymentService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public PaymentSummaryResponse summary(Integer reservationId) {
        Reservation reservation = requireReservation(reservationId);
        return toSummary(reservation, netPaid(reservationId));
    }

    @Transactional
    public PaymentResponse record(Integer reservationId, RecordPaymentRequest request, String actorEmail) {
        Reservation reservation = lockReservation(reservationId);
        ensureReceiptNotIssued(reservationId);
        BigDecimal amount = money(request.amount());
        var payer = splitBillingService.payerForPayment(reservationId, request.payerId());
        boolean closedStay = reservation.getStatus() == ReservationStatus.CANCELLED
                || reservation.getStatus() == ReservationStatus.NO_SHOW;
        if (closedStay) {
            // Each payer settles only their own share of the penalty; another payer's refund does not offset it.
            var line = splitBillingService.balanceOf(splitBillingService.split(reservation), request.payerId());
            if (line.balance().signum() <= 0) {
                throw new DomainConflictException(line.name() + " owes nothing on this cancelled or no-show reservation.");
            }
            if (amount.compareTo(line.balance()) > 0) {
                throw new DomainConflictException("Only the unpaid penalty share of " + line.name() + " ("
                        + line.balance().toPlainString() + ") can be collected.");
            }
        }
        requireOpenDepositDeadline(reservation);

        ensureNetWithinObligation(reservation, netPaid(reservationId).add(amount));
        if (payer != null && !closedStay) {
            var share = splitBillingService.balanceOf(splitBillingService.split(reservation), payer.getReservationPayerId());
            if (amount.compareTo(share.balance()) > 0) {
                throw new DomainConflictException("The payment exceeds the open balance of " + payer.getName()
                        + " (" + share.balance().max(ZERO).toPlainString() + ").");
            }
        }

        if (closedStay && payer == null) {
            // Name the payer explicitly so the settlement stays per payer.
            payer = splitBillingService.primaryPayer(reservationId);
        }
        Payment payment = new Payment();
        payment.setReservation(reservation);
        payment.setPayer(payer);
        payment.setType(PaymentType.PAYMENT);
        payment.setMethod(request.method());
        payment.setAmount(amount);
        payment.setReference(normalizeNullable(request.reference()));
        payment.setReason(normalizeNullable(request.note()) == null
                ? "Payment recorded."
                : normalizeNullable(request.note()));
        AppUser actor = requireActor(actorEmail);
        payment.setRecordedBy(actor);
        Payment saved = paymentRepository.saveAndFlush(payment);
        confirmWhenDepositIsCovered(reservation, actor);
        auditLogService.record(AuditEvent.PAYMENT_RECORDED, actor, reservation, reservation.getApartment(), null,
                "Payment recorded.");
        return toResponse(saved);
    }

    @Transactional
    public PaymentResponse correct(
            Integer reservationId, Long paymentId, CorrectPaymentRequest request, String actorEmail
    ) {
        Reservation reservation = lockReservation(reservationId);
        ensureReceiptNotIssued(reservationId);
        Payment original = requireOriginalPayment(reservationId, paymentId);
        ensureNotReversed(original);

        BigDecimal correction = money(request.amount());
        if (correction.signum() > 0) {
            if (reservation.getStatus() == ReservationStatus.CANCELLED
                    || reservation.getStatus() == ReservationStatus.NO_SHOW) {
                throw new DomainConflictException("A closed reservation cannot receive a positive correction.");
            }
            requireOpenDepositDeadline(reservation);
        }
        if (correction.signum() == 0) {
            throw new IllegalArgumentException("Correction amount must not be zero.");
        }
        BigDecimal effectiveOriginal = remainingAmount(original);
        if (effectiveOriginal.add(correction).signum() < 0) {
            throw new DomainConflictException("A correction cannot reduce a payment below zero.");
        }
        ensureNetWithinObligation(reservation, netPaid(reservationId).add(correction));

        Payment payment = referencedEntry(
                reservation, original, PaymentType.CORRECTION, correction, request.reason(), actorEmail);
        Payment saved = paymentRepository.saveAndFlush(payment);
        confirmWhenDepositIsCovered(reservation, saved.getRecordedBy());
        auditLogService.record(AuditEvent.PAYMENT_CORRECTED, saved.getRecordedBy(), reservation,
                reservation.getApartment(), null, "Payment corrected.");
        return toResponse(saved);
    }

    @Transactional
    public PaymentResponse reverse(
            Integer reservationId, Long paymentId, ReversePaymentRequest request, String actorEmail
    ) {
        Reservation reservation = lockReservation(reservationId);
        ensureReceiptNotIssued(reservationId);
        Payment original = requireOriginalPayment(reservationId, paymentId);
        ensureNotReversed(original);

        BigDecimal remainingEffect = remainingAmount(original);
        if (remainingEffect.signum() <= 0) {
            throw new DomainConflictException("The payment has no remaining amount to reverse.");
        }
        BigDecimal reversal = remainingEffect.negate();
        ensureNetWithinObligation(reservation, netPaid(reservationId).add(reversal));

        Payment payment = referencedEntry(
                reservation, original, PaymentType.REVERSAL, reversal, request.reason(), actorEmail);
        Payment saved = paymentRepository.saveAndFlush(payment);
        auditLogService.record(AuditEvent.PAYMENT_REVERSED, saved.getRecordedBy(), reservation,
                reservation.getApartment(), null, "Payment reversed.");
        return toResponse(saved);
    }

    @Transactional
    public PaymentResponse refund(
            Integer reservationId, Long paymentId, RefundPaymentRequest request, String actorEmail
    ) {
        Reservation reservation = lockReservation(reservationId);
        ensureReceiptNotIssued(reservationId);
        Payment original = requireOriginalPayment(reservationId, paymentId);
        ensureNotReversed(original);
        BigDecimal amount = money(request.amount());
        if (amount.signum() <= 0 || amount.compareTo(remainingAmount(original)) > 0) {
            throw new DomainConflictException("The refund must be positive and cannot exceed the remaining payment.");
        }
        BigDecimal netBefore = netPaid(reservationId);
        ensureNetWithinObligation(reservation, netBefore.subtract(amount));
        if (CancellationPenaltyService.isClosed(reservation.getStatus())) {
            // The refund goes back to the payer of the original payment, up to what that payer overpaid.
            var payer = SplitBillingService.payerOf(original);
            var line = splitBillingService.balanceOf(splitBillingService.split(reservation),
                    payer == null ? null : payer.getReservationPayerId());
            BigDecimal refundable = line.balance().negate().max(ZERO);
            if (amount.compareTo(refundable) > 0) {
                throw new DomainConflictException("The refund cannot exceed the refundable amount of "
                        + refundable.toPlainString() + " for " + line.name() + ".");
            }
        }
        Payment refund = referencedEntry(
                reservation, original, PaymentType.REFUND, amount.negate(), request.reason(), actorEmail);
        refund.setReference(normalizeNullable(request.reference()));
        Payment saved = paymentRepository.saveAndFlush(refund);
        auditLogService.record(AuditEvent.PAYMENT_CORRECTED, saved.getRecordedBy(), reservation,
                reservation.getApartment(), null, "Refund recorded.");
        return toResponse(saved);
    }

    private Payment referencedEntry(
            Reservation reservation,
            Payment original,
            PaymentType type,
            BigDecimal amount,
            String reason,
            String actorEmail
    ) {
        Payment payment = new Payment();
        payment.setReservation(reservation);
        payment.setType(type);
        payment.setMethod(original.getMethod());
        payment.setAmount(amount);
        payment.setReferencedPayment(original);
        payment.setPayer(original.getPayer());
        payment.setReason(reason.trim());
        payment.setRecordedBy(requireActor(actorEmail));
        return payment;
    }

    private Payment requireOriginalPayment(Integer reservationId, Long paymentId) {
        Payment payment = paymentRepository.findByPaymentIdAndReservationReservationId(paymentId, reservationId)
                .orElseThrow(() -> new EntityNotFoundException("Payment not found for the reservation."));
        if (payment.getType() != PaymentType.PAYMENT) {
            throw new DomainConflictException("Corrections and reversals must reference an original payment.");
        }
        return payment;
    }

    private void ensureNotReversed(Payment original) {
        if (paymentRepository.existsByReferencedPaymentPaymentIdAndType(
                original.getPaymentId(), PaymentType.REVERSAL)) {
            throw new DomainConflictException("The payment has already been reversed.");
        }
    }

    private void ensureReceiptNotIssued(Integer reservationId) {
        if (demoReceiptRepository.existsByReservationReservationId(reservationId)) {
            throw new DomainConflictException("Payments cannot change after a demo receipt is issued.");
        }
    }

    private static void requireOpenDepositDeadline(Reservation reservation) {
        if (reservation.getStatus() == ReservationStatus.EXPIRED
                || (reservation.getStatus() == ReservationStatus.PENDING_DEPOSIT
                && reservation.getDepositDueAt() != null
                && !reservation.getDepositDueAt().isAfter(java.time.Instant.now()))) {
            throw new DomainConflictException("The deposit deadline has passed.");
        }
    }

    private void ensureNetWithinObligation(Reservation reservation, BigDecimal proposedNet) {
        if (proposedNet.signum() < 0) {
            throw new DomainConflictException("Net payments cannot be negative.");
        }
        if (proposedNet.compareTo(totalDue(reservation)) > 0) {
            throw new DomainConflictException("Net payments cannot exceed the reservation total.");
        }
    }

    private Reservation requireReservation(Integer reservationId) {
        return reservationRepository.findById(reservationId)
                .orElseThrow(() -> new EntityNotFoundException("Reservation not found."));
    }

    private Reservation lockReservation(Integer reservationId) {
        return reservationRepository.findByIdForUpdate(reservationId)
                .orElseThrow(() -> new EntityNotFoundException("Reservation not found."));
    }

    private AppUser requireActor(String email) {
        return appUserRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new EntityNotFoundException("Authenticated user not found."));
    }

    private BigDecimal netPaid(Integer reservationId) {
        return money(paymentRepository.netPaid(reservationId));
    }

    private BigDecimal remainingAmount(Payment original) {
        return original.getAmount().add(money(paymentRepository.adjustmentTotal(original.getPaymentId())));
    }

    static PaymentStatus deriveStatus(BigDecimal netPaid, BigDecimal totalDue) {
        if (netPaid.signum() <= 0) {
            return PaymentStatus.UNPAID;
        }
        return netPaid.compareTo(totalDue) < 0 ? PaymentStatus.PARTIALLY_PAID : PaymentStatus.PAID;
    }

    BigDecimal totalDue(Reservation reservation) {
        return reservationPricingService.totalDue(reservation);
    }

    private void confirmWhenDepositIsCovered(Reservation reservation, AppUser actor) {
        if (reservation.getStatus() != ReservationStatus.PENDING_DEPOSIT
                || netPaid(reservation.getReservationId()).compareTo(reservation.getDepositRequired()) < 0) {
            return;
        }
        reservation.setStatus(ReservationStatus.CONFIRMED);
        ReservationStatusHistory history = new ReservationStatusHistory();
        history.setReservation(reservation);
        history.setStatus(ReservationStatus.CONFIRMED);
        history.setChangedBy(actor);
        history.setReason("Required deposit received.");
        reservationStatusHistoryRepository.save(history);
    }

    private PaymentSummaryResponse toSummary(Reservation reservation, BigDecimal netPaid) {
        boolean cancelledStay = CancellationPenaltyService.isClosed(reservation.getStatus());
        if (!cancelledStay) {
            BigDecimal totalDue = totalDue(reservation);
            return new PaymentSummaryResponse(
                    reservation.getReservationId(), totalDue, netPaid, totalDue.subtract(netPaid).max(ZERO),
                    deriveStatus(netPaid, totalDue), ZERO, ZERO, ZERO);
        }
        // After a cancellation or no-show each payer owes only their share of the penalty.
        // Debts and refunds are added per payer, so one payer's refund never hides another's debt.
        BigDecimal penalty = penalty(reservation);
        BigDecimal outstanding = ZERO;
        BigDecimal refundDue = ZERO;
        BigDecimal retained = ZERO;
        for (var line : splitBillingService.split(reservation).payers()) {
            outstanding = outstanding.add(line.balance().max(ZERO));
            refundDue = refundDue.add(line.balance().negate().max(ZERO));
            retained = retained.add(line.paid().min(line.due()).max(ZERO));
        }
        return new PaymentSummaryResponse(
                reservation.getReservationId(), penalty, netPaid, outstanding,
                outstanding.signum() == 0 ? deriveStatus(netPaid, penalty)
                        : deriveStatus(penalty.subtract(outstanding), penalty),
                refundDue, penalty, retained);
    }

    private static BigDecimal penalty(Reservation reservation) {
        return reservation.getPenaltyAmount() == null ? ZERO : money(reservation.getPenaltyAmount());
    }

    private static PaymentResponse toResponse(Payment payment) {
        return new PaymentResponse(
                payment.getPaymentId(), payment.getReservation().getReservationId(), payment.getType(),
                payment.getAmount(), payment.getReferencedPayment() == null
                        ? null : payment.getReferencedPayment().getPaymentId(),
                payment.getReference(), payment.getReason(), payment.getRecordedBy().getUserId(),
                payment.getRecordedAt(), payment.getMethod(),
                payment.getPayer() == null ? null : payment.getPayer().getReservationPayerId(),
                payment.getPayer() == null ? null : payment.getPayer().getName());
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.UNNECESSARY);
    }

    private static String normalizeNullable(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
