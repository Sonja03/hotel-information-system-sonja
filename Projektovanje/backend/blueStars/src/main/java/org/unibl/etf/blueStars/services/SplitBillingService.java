package org.unibl.etf.blueStars.services;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.exceptions.DomainConflictException;
import org.unibl.etf.blueStars.models.entities.*;
import org.unibl.etf.blueStars.models.enums.ChargeCategory;
import org.unibl.etf.blueStars.models.enums.PayerType;
import org.unibl.etf.blueStars.models.enums.ReservationStatus;
import org.unibl.etf.blueStars.models.requests.AssignChargesRequest;
import org.unibl.etf.blueStars.models.requests.ReservationPayerRequest;
import org.unibl.etf.blueStars.models.responses.BillSplitResponse;
import org.unibl.etf.blueStars.models.responses.ReservationPayerResponse;
import org.unibl.etf.blueStars.models.responses.ReservationPricingResponse;
import org.unibl.etf.blueStars.repositories.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * Splits one reservation bill between payers, for example a company paying the
 * room and the guest paying extras. Each charge category belongs to one payer;
 * payments attributed to a payer reduce that payer's balance.
 */
@Service
@RequiredArgsConstructor
public class SplitBillingService {
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final ReservationRepository reservationRepository;
    private final ReservationPayerRepository payerRepository;
    private final ReservationChargeAssignmentRepository assignmentRepository;
    private final PaymentRepository paymentRepository;
    private final DemoReceiptRepository demoReceiptRepository;
    private final ReservationPricingService pricingService;

    @Transactional(readOnly = true)
    public List<ReservationPayerResponse> payers(Integer reservationId) {
        requireReservation(reservationId);
        return payerRepository.findByReservationReservationIdOrderByReservationPayerIdAsc(reservationId)
                .stream().map(ReservationPayerResponse::from).toList();
    }

    @Transactional
    public ReservationPayerResponse addPayer(Integer reservationId, ReservationPayerRequest request) {
        Reservation reservation = lockEditable(reservationId);
        String name = request.name().trim();
        if (payerRepository.existsByReservationReservationIdAndNameIgnoreCase(reservationId, name)) {
            throw new DomainConflictException("This payer is already on the reservation.");
        }
        List<ReservationPayer> existing = payerRepository.findByReservationReservationIdOrderByReservationPayerIdAsc(reservationId);
        boolean primary = request.primary() || existing.isEmpty();
        if (primary) {
            clearPrimary(existing);
        }
        ReservationPayer payer = new ReservationPayer();
        payer.setReservation(reservation);
        apply(payer, request, name);
        payer.setPrimary(primary);
        return ReservationPayerResponse.from(payerRepository.saveAndFlush(payer));
    }

    @Transactional
    public ReservationPayerResponse updatePayer(Integer reservationId, Integer payerId, ReservationPayerRequest request) {
        lockEditable(reservationId);
        ReservationPayer payer = requirePayer(reservationId, payerId);
        String name = request.name().trim();
        if (payerRepository.existsByReservationReservationIdAndNameIgnoreCaseAndReservationPayerIdNot(
                reservationId, name, payerId)) {
            throw new DomainConflictException("This payer is already on the reservation.");
        }
        if (payer.isPrimary() && !request.primary()) {
            throw new DomainConflictException("Mark another payer as primary instead.");
        }
        if (request.primary() && !payer.isPrimary()) {
            clearPrimary(payerRepository.findByReservationReservationIdOrderByReservationPayerIdAsc(reservationId));
        }
        apply(payer, request, name);
        payer.setPrimary(request.primary());
        return ReservationPayerResponse.from(payerRepository.saveAndFlush(payer));
    }

    @Transactional
    public void removePayer(Integer reservationId, Integer payerId) {
        lockEditable(reservationId);
        ReservationPayer payer = requirePayer(reservationId, payerId);
        List<ReservationPayer> payers = payerRepository.findByReservationReservationIdOrderByReservationPayerIdAsc(reservationId);
        if (payer.isPrimary() && payers.size() > 1) {
            throw new DomainConflictException("Mark another payer as primary before removing this one.");
        }
        boolean hasPayments = paymentRepository.findByReservationReservationIdOrderByRecordedAtDescPaymentIdDesc(reservationId)
                .stream().anyMatch(entry -> entry.getPayer() != null
                        && entry.getPayer().getReservationPayerId().equals(payerId));
        if (hasPayments) {
            throw new DomainConflictException("A payer with recorded payments cannot be removed.");
        }
        assignmentRepository.findByReservationId(reservationId).stream()
                .filter(item -> item.getPayer().getReservationPayerId().equals(payerId))
                .forEach(assignmentRepository::delete);
        payerRepository.delete(payer);
        payerRepository.flush();
    }

    @Transactional
    public BillSplitResponse assign(Integer reservationId, AssignChargesRequest request) {
        lockEditable(reservationId);
        Map<Integer, ReservationPayer> payers = new HashMap<>();
        payerRepository.findByReservationReservationIdOrderByReservationPayerIdAsc(reservationId)
                .forEach(payer -> payers.put(payer.getReservationPayerId(), payer));
        for (ChargeCategory category : ChargeCategory.values()) {
            Integer payerId = request.assignments().get(category);
            var key = new ReservationChargeAssignment.Key(reservationId, category);
            if (payerId == null) {
                assignmentRepository.findById(key).ifPresent(assignmentRepository::delete);
                continue;
            }
            ReservationPayer payer = payers.get(payerId);
            if (payer == null) {
                throw new EntityNotFoundException("Payer is not part of this reservation.");
            }
            ReservationChargeAssignment assignment = assignmentRepository.findById(key)
                    .orElseGet(ReservationChargeAssignment::new);
            assignment.setReservationId(reservationId);
            assignment.setChargeCategory(category);
            assignment.setPayer(payer);
            assignmentRepository.save(assignment);
        }
        assignmentRepository.flush();
        return split(reservationId);
    }

    @Transactional(readOnly = true)
    public BillSplitResponse split(Integer reservationId) {
        return split(requireReservation(reservationId));
    }

    BillSplitResponse split(Reservation reservation) {
        return split(reservation, null);
    }

    /**
     * Split of the bill; with {@code penalty} set, every category carries its share of
     * that penalty, which previews a cancellation before the reservation is closed.
     */
    BillSplitResponse split(Reservation reservation, BigDecimal penalty) {
        Integer reservationId = reservation.getReservationId();
        Map<ChargeCategory, BigDecimal> charges = penalty == null ? charges(reservation)
                : shareOf(baseCharges(reservation), money(penalty));
        BigDecimal total = charges.values().stream().reduce(ZERO, BigDecimal::add);
        List<ReservationPayer> payers = payerRepository.findByReservationReservationIdOrderByReservationPayerIdAsc(reservationId);
        List<Payment> payments = paymentRepository.findByReservationReservationIdOrderByRecordedAtDescPaymentIdDesc(reservationId);
        BigDecimal netPaid = payments.stream().map(Payment::getAmount).reduce(ZERO, BigDecimal::add);

        if (payers.isEmpty()) {
            BookingContact contact = reservation.getContact();
            String name = contact == null ? null
                    : contact.getPayerName() != null ? contact.getPayerName() : contact.getHolderName();
            BillSplitResponse.PayerBalance only = new BillSplitResponse.PayerBalance(null,
                    name == null ? "Nosilac rezervacije" : name, PayerType.GUEST, true,
                    List.of(ChargeCategory.values()), total, netPaid, total.subtract(netPaid));
            return new BillSplitResponse(reservationId, total, netPaid, total.subtract(netPaid),
                    total.compareTo(netPaid) == 0, charges, List.of(only));
        }

        ReservationPayer primary = payers.stream().filter(ReservationPayer::isPrimary).findFirst().orElse(payers.get(0));
        Map<ChargeCategory, Integer> owner = new EnumMap<>(ChargeCategory.class);
        for (ChargeCategory category : ChargeCategory.values()) {
            owner.put(category, primary.getReservationPayerId());
        }
        assignmentRepository.findByReservationId(reservationId)
                .forEach(item -> owner.put(item.getChargeCategory(), item.getPayer().getReservationPayerId()));

        Map<Integer, BigDecimal> paid = new HashMap<>();
        for (Payment entry : payments) {
            ReservationPayer payer = payerOf(entry);
            Integer payerId = payer == null ? primary.getReservationPayerId() : payer.getReservationPayerId();
            paid.merge(payerId, entry.getAmount(), BigDecimal::add);
        }

        List<BillSplitResponse.PayerBalance> balances = new ArrayList<>();
        boolean settled = true;
        for (ReservationPayer payer : payers) {
            List<ChargeCategory> categories = Arrays.stream(ChargeCategory.values())
                    .filter(category -> owner.get(category).equals(payer.getReservationPayerId())).toList();
            BigDecimal due = categories.stream().map(charges::get).reduce(ZERO, BigDecimal::add);
            BigDecimal payerPaid = money(paid.getOrDefault(payer.getReservationPayerId(), ZERO));
            BigDecimal balance = due.subtract(payerPaid);
            settled &= balance.signum() == 0;
            balances.add(new BillSplitResponse.PayerBalance(payer.getReservationPayerId(), payer.getName(),
                    payer.getPayerType(), payer.isPrimary(), categories, due, payerPaid, balance));
        }
        return new BillSplitResponse(reservationId, total, netPaid, total.subtract(netPaid), settled, charges, balances);
    }

    /** Payer whose balance a payment changes; adjustments follow their original payment. */
    static ReservationPayer payerOf(Payment entry) {
        if (entry.getPayer() != null) {
            return entry.getPayer();
        }
        return entry.getReferencedPayment() == null ? null : entry.getReferencedPayment().getPayer();
    }

    /** Primary payer record, or null when the reservation has a single implicit payer. */
    ReservationPayer primaryPayer(Integer reservationId) {
        List<ReservationPayer> payers = payerRepository.findByReservationReservationIdOrderByReservationPayerIdAsc(reservationId);
        return payers.stream().filter(ReservationPayer::isPrimary).findFirst()
                .orElse(payers.isEmpty() ? null : payers.get(0));
    }

    /** Validates that a payer can receive a payment of the given amount. */
    @Transactional(readOnly = true)
    public ReservationPayer payerForPayment(Integer reservationId, Integer payerId) {
        return payerId == null ? null : requirePayer(reservationId, payerId);
    }

    /**
     * Balance line of one payer; {@code null} means the payer that receives money taken
     * without a chosen payer (the primary payer, or the single implicit payer).
     */
    BillSplitResponse.PayerBalance balanceOf(BillSplitResponse split, Integer payerId) {
        return split.payers().stream()
                .filter(line -> payerId == null ? line.primary() : payerId.equals(line.payerId()))
                .findFirst()
                .orElseThrow(() -> new EntityNotFoundException("Payer is not part of this reservation."));
    }

    private Map<ChargeCategory, BigDecimal> charges(Reservation reservation) {
        Map<ChargeCategory, BigDecimal> charges = baseCharges(reservation);
        if (CancellationPenaltyService.isClosed(reservation.getStatus())) {
            return shareOf(charges, reservation.getPenaltyAmount() == null || reservation.getStatus() == ReservationStatus.EXPIRED
                    ? ZERO : money(reservation.getPenaltyAmount()));
        }
        return charges;
    }

    private Map<ChargeCategory, BigDecimal> baseCharges(Reservation reservation) {
        ReservationPricingResponse pricing = pricingService.pricing(reservation);
        Map<ChargeCategory, BigDecimal> charges = new EnumMap<>(ChargeCategory.class);
        charges.put(ChargeCategory.ACCOMMODATION, money(pricing.accommodationTotal()));
        charges.put(ChargeCategory.BOARD, money(pricing.boardTotal()));
        charges.put(ChargeCategory.PACKAGE, money(pricing.packageTotal()));
        charges.put(ChargeCategory.EXTRAS, money(pricing.extrasTotal()));
        BigDecimal discount = money(pricing.promotionDiscount().add(pricing.voucherAmount()));
        for (ChargeCategory category : ChargeCategory.values()) {
            if (discount.signum() == 0) {
                break;
            }
            BigDecimal reduction = discount.min(charges.get(category));
            charges.put(category, charges.get(category).subtract(reduction));
            discount = discount.subtract(reduction);
        }
        return charges;
    }

    /** After a cancellation each category carries its proportional share of the penalty. */
    private static Map<ChargeCategory, BigDecimal> shareOf(Map<ChargeCategory, BigDecimal> charges, BigDecimal penalty) {
        BigDecimal total = charges.values().stream().reduce(ZERO, BigDecimal::add);
        Map<ChargeCategory, BigDecimal> shares = new EnumMap<>(ChargeCategory.class);
        BigDecimal assigned = ZERO;
        ChargeCategory last = null;
        for (ChargeCategory category : ChargeCategory.values()) {
            BigDecimal share = total.signum() == 0 ? ZERO
                    : penalty.multiply(charges.get(category)).divide(total, 2, RoundingMode.DOWN);
            shares.put(category, share);
            assigned = assigned.add(share);
            if (charges.get(category).signum() > 0) {
                last = category;
            }
        }
        if (last != null) {
            shares.put(last, shares.get(last).add(penalty.subtract(assigned)));
        }
        return shares;
    }

    private Reservation lockEditable(Integer reservationId) {
        Reservation reservation = reservationRepository.findByIdForUpdate(reservationId)
                .orElseThrow(() -> new EntityNotFoundException("Reservation not found."));
        if (demoReceiptRepository.existsByReservationReservationId(reservationId)) {
            throw new DomainConflictException("Payers cannot change after a demo receipt is issued.");
        }
        return reservation;
    }

    private Reservation requireReservation(Integer reservationId) {
        return reservationRepository.findById(reservationId)
                .orElseThrow(() -> new EntityNotFoundException("Reservation not found."));
    }

    private ReservationPayer requirePayer(Integer reservationId, Integer payerId) {
        return payerRepository.findByReservationPayerIdAndReservationReservationId(payerId, reservationId)
                .orElseThrow(() -> new EntityNotFoundException("Payer is not part of this reservation."));
    }

    private void clearPrimary(List<ReservationPayer> payers) {
        payers.stream().filter(ReservationPayer::isPrimary).forEach(current -> {
            current.setPrimary(false);
            payerRepository.saveAndFlush(current);
        });
    }

    private static void apply(ReservationPayer payer, ReservationPayerRequest request, String name) {
        payer.setName(name);
        payer.setPayerType(request.payerType());
        payer.setTaxId(blankToNull(request.taxId()));
        payer.setEmail(blankToNull(request.email()));
        payer.setAddress(blankToNull(request.address()));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }
}
