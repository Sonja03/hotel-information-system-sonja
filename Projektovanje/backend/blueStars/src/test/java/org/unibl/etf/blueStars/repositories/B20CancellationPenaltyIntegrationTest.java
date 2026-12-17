package org.unibl.etf.blueStars.repositories;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.models.entities.AppUser;
import org.unibl.etf.blueStars.models.entities.CancellationPolicy;
import org.unibl.etf.blueStars.models.enums.PaymentMethod;
import org.unibl.etf.blueStars.models.enums.ReservationStatus;
import org.unibl.etf.blueStars.models.enums.UserRole;
import org.unibl.etf.blueStars.models.requests.*;
import org.unibl.etf.blueStars.services.*;
import org.unibl.etf.blueStars.services.interfaces.S3Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Cancellation and no-show settlement with the terms copied onto the reservation:
 * retained penalty, refund through the payment ledger and an unpaid penalty as debt.
 */
@SpringBootTest
@Transactional
class B20CancellationPenaltyIntegrationTest {
    private static final ZoneId HOTEL_ZONE = ZoneId.of("Europe/Sarajevo");

    @Autowired ReservationService reservationService;
    @Autowired PaymentService paymentService;
    @Autowired CancellationPenaltyService penaltyService;
    @Autowired CancellationPolicyService policyService;
    @Autowired CancellationPolicyRepository policyRepository;
    @Autowired ApartmentService apartmentService;
    @Autowired ApartmentTypeService apartmentTypeService;
    @Autowired AppUserRepository appUserRepository;
    @Autowired JdbcTemplate jdbcTemplate;

    @MockitoBean S3Service s3Service;

    @Test
    void freeCancellationReturnsEverythingPaid() {
        Fixture f = fixture();
        var booking = book(f, LocalDate.now(HOTEL_ZONE).plusDays(10), 1);
        paymentService.record(booking.reservationId(), payment("120.00"), f.email());

        var quote = penaltyService.quote(booking.reservationId(), ReservationStatus.CANCELLED);
        assertThat(quote.policyName()).isEqualTo("Standardni uslovi");
        assertThat(quote.freeOfCharge()).isTrue();
        assertThat(quote.refundDue()).isEqualByComparingTo("120.00");
        assertThat(quote.terms()).contains("3 dana prije dolaska");

        reservationService.changeStatus(booking.reservationId(), new ChangeReservationStatusRequest(
                ReservationStatus.CANCELLED, "Guest changed plans", new BigDecimal("0.00")), f.email());
        var summary = paymentService.summary(booking.reservationId());
        assertThat(summary.penaltyAmount()).isEqualByComparingTo("0.00");
        assertThat(summary.refundDue()).isEqualByComparingTo("120.00");
    }

    @Test
    void lateCancellationKeepsThePenaltyAndLimitsTheRefund() {
        Fixture f = fixture();
        var booking = book(f, LocalDate.now(HOTEL_ZONE).plusDays(1), 1);
        var paid = paymentService.record(booking.reservationId(), payment("150.00"), f.email());

        var quote = penaltyService.quote(booking.reservationId(), ReservationStatus.CANCELLED);
        assertThat(quote.freeOfCharge()).isFalse();
        assertThat(quote.penaltyPercent()).isEqualByComparingTo("50.00");
        assertThat(quote.reservationTotal()).isEqualByComparingTo("200.00");
        assertThat(quote.penaltyAmount()).isEqualByComparingTo("100.00");
        assertThat(quote.retainedAmount()).isEqualByComparingTo("100.00");
        assertThat(quote.refundDue()).isEqualByComparingTo("50.00");
        assertThat(quote.debt()).isEqualByComparingTo("0.00");

        assertThatThrownBy(() -> reservationService.changeStatus(booking.reservationId(),
                new ChangeReservationStatusRequest(ReservationStatus.CANCELLED, "Late", new BigDecimal("80.00")),
                f.email())).hasMessageContaining("penalty changed");
        reservationService.changeStatus(booking.reservationId(), new ChangeReservationStatusRequest(
                ReservationStatus.CANCELLED, "Guest cancelled late", new BigDecimal("100.00")), f.email());

        var settled = penaltyService.quote(booking.reservationId(), null);
        assertThat(settled.settled()).isTrue();
        assertThat(settled.penaltyAmount()).isEqualByComparingTo("100.00");
        assertThat(reservationService.statusHistory(booking.reservationId()).get(0).reason()).contains("Penalty 100.00");

        assertThatThrownBy(() -> paymentService.refund(booking.reservationId(), paid.paymentId(),
                new RefundPaymentRequest(new BigDecimal("60.00"), "Too much", null), f.email()))
                .hasMessageContaining("refundable amount of 50.00");
        paymentService.refund(booking.reservationId(), paid.paymentId(),
                new RefundPaymentRequest(new BigDecimal("50.00"), "Refund above penalty", "RF-1"), f.email());
        var summary = paymentService.summary(booking.reservationId());
        assertThat(summary.netPaid()).isEqualByComparingTo("100.00");
        assertThat(summary.retainedAmount()).isEqualByComparingTo("100.00");
        assertThat(summary.refundDue()).isEqualByComparingTo("0.00");
        assertThat(summary.outstandingBalance()).isEqualByComparingTo("0.00");
    }

    @Test
    void unpaidPenaltyBecomesADebtThatCanBeCollected() {
        Fixture f = fixture();
        var booking = book(f, LocalDate.now(HOTEL_ZONE).plusDays(2), 1);
        paymentService.record(booking.reservationId(), payment("20.00"), f.email());
        reservationService.changeStatus(booking.reservationId(),
                new ChangeReservationStatusRequest(ReservationStatus.CANCELLED, "Cancelled two days before"), f.email());

        var summary = paymentService.summary(booking.reservationId());
        assertThat(summary.totalDue()).isEqualByComparingTo("100.00");
        assertThat(summary.outstandingBalance()).isEqualByComparingTo("80.00");
        assertThat(penaltyService.quote(booking.reservationId(), null).debt()).isEqualByComparingTo("80.00");

        assertThatThrownBy(() -> paymentService.record(booking.reservationId(), payment("90.00"), f.email()))
                .hasMessageContaining("unpaid penalty share of Nosilac rezervacije (80.00)");
        paymentService.record(booking.reservationId(), payment("80.00"), f.email());
        assertThat(paymentService.summary(booking.reservationId()).outstandingBalance()).isEqualByComparingTo("0.00");
        assertThatThrownBy(() -> paymentService.record(booking.reservationId(), payment("1.00"), f.email()))
                .hasMessageContaining("owes nothing");
        // The database enforces the same limit for direct writes.
        assertThatThrownBy(() -> jdbcTemplate.update("""
                insert into efikas.payment ("ReservationId", "Type", "Amount", "Reason", "RecordedBy")
                values (?, 'PAYMENT', 0.01, 'Direct write', ?)
                """, booking.reservationId(), f.userId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("unpaid penalty");
    }

    @Test
    void noShowUsesItsOwnPercentage() {
        Fixture f = fixture();
        var booking = book(f, LocalDate.now(HOTEL_ZONE), 1);
        assertThat(penaltyService.quote(booking.reservationId(), ReservationStatus.NO_SHOW).penaltyAmount())
                .isEqualByComparingTo("200.00");
        reservationService.changeStatus(booking.reservationId(),
                new ChangeReservationStatusRequest(ReservationStatus.NO_SHOW, "Guest did not arrive"), f.email());
        var summary = paymentService.summary(booking.reservationId());
        assertThat(summary.penaltyAmount()).isEqualByComparingTo("200.00");
        assertThat(summary.outstandingBalance()).isEqualByComparingTo("200.00");
    }

    @Test
    void reservationKeepsTheTermsValidWhenItWasMade() {
        Fixture f = fixture();
        var booking = book(f, LocalDate.now(HOTEL_ZONE).plusDays(1), 1);
        CancellationPolicy standard = policyRepository.findFirstByDefaultPolicyTrueAndActiveTrue().orElseThrow();
        policyService.update(standard.getCancellationPolicyId(), new CancellationPolicyRequest(standard.getName(),
                standard.getDescription(), 3, new BigDecimal("80.00"), new BigDecimal("100.00"), false, true, true));
        assertThat(penaltyService.quote(booking.reservationId(), ReservationStatus.CANCELLED).penaltyAmount())
                .isEqualByComparingTo("100.00");
        assertThat(penaltyService.quote(book(f, LocalDate.now(HOTEL_ZONE).plusDays(1), 1, true).reservationId(),
                ReservationStatus.CANCELLED).penaltyAmount()).isEqualByComparingTo("160.00");
    }

    @Test
    void nonRefundableTariffChargesEvenEarlyCancellations() {
        Fixture f = fixture();
        Integer nonRefundableId = policyService.list(false).stream()
                .filter(policy -> policy.nonRefundable()).findFirst().orElseThrow().cancellationPolicyId();
        var plan = policyService.assignToRatePlan(2, new AssignCancellationPolicyRequest(nonRefundableId));
        assertThat(plan.cancellationPolicyName()).isEqualTo("Nepovratna tarifa");

        var booking = book(f, LocalDate.now(HOTEL_ZONE).plusDays(30), 2);
        var quote = penaltyService.quote(booking.reservationId(), ReservationStatus.CANCELLED);
        assertThat(quote.policyName()).isEqualTo("Nepovratna tarifa");
        assertThat(quote.penaltyAmount()).isEqualByComparingTo(quote.reservationTotal());
        assertThat(quote.terms()).startsWith("Nepovratna tarifa");
    }

    private ReservationDetailsView book(Fixture f, LocalDate arrival, int ratePlanId) {
        return book(f, arrival, ratePlanId, false);
    }

    private ReservationDetailsView book(Fixture f, LocalDate arrival, int ratePlanId, boolean secondRoom) {
        var created = reservationService.create(new CreateReservationRequest(secondRoom ? f.secondRoom() : f.room(),
                arrival, arrival.plusDays(2), 2, 0, null, ratePlanId, null, null, null, List.of(), null, null),
                f.email());
        return new ReservationDetailsView(created.reservationId());
    }

    private static RecordPaymentRequest payment(String amount) {
        return new RecordPaymentRequest(new BigDecimal(amount), null, null, PaymentMethod.CARD);
    }

    private Fixture fixture() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppUser user = new AppUser();
        user.setName("Penalty");
        user.setSurname("Agent");
        user.setJmbg(String.format("%013d", Integer.toUnsignedLong(suffix.hashCode()) % 10_000_000_000_000L));
        user.setPasswordHash("not-a-real-password-hash");
        user.setEmail("penalty-agent-" + suffix + "@example.invalid");
        user.setRole(UserRole.AGENT);
        user.setAddress("Penalty test address");
        user.setActive(true);
        user = appUserRepository.saveAndFlush(user);
        var type = apartmentTypeService.create(new ApartmentTypeRequest(
                "Penalty type " + suffix, null, 2, new BigDecimal("100.00")));
        var room = apartmentService.create(new ApartmentRequest(
                "Penalty room " + suffix, "Penalty address", 1, type.apartmentTypeId()), user.getEmail());
        var second = apartmentService.create(new ApartmentRequest(
                "Penalty room 2 " + suffix, "Penalty address", 1, type.apartmentTypeId()), user.getEmail());
        return new Fixture(user.getEmail(), user.getUserId(), room.apartmentId(), second.apartmentId());
    }

    private record Fixture(String email, Integer userId, Integer room, Integer secondRoom) {
    }

    private record ReservationDetailsView(Integer reservationId) {
    }
}
