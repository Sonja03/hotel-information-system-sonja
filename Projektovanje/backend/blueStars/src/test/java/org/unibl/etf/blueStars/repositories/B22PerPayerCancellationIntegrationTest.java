package org.unibl.etf.blueStars.repositories;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.models.entities.AppUser;
import org.unibl.etf.blueStars.models.enums.*;
import org.unibl.etf.blueStars.models.requests.*;
import org.unibl.etf.blueStars.models.responses.CancellationQuoteResponse;
import org.unibl.etf.blueStars.services.*;
import org.unibl.etf.blueStars.services.interfaces.S3Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Late cancellation with two payers: the company paid more than its share of the penalty
 * and must get money back, while the guest still owes their share. The two amounts must
 * not cancel each other out.
 */
@SpringBootTest
@Transactional
class B22PerPayerCancellationIntegrationTest {
    @Autowired ReservationService reservations;
    @Autowired PaymentService payments;
    @Autowired SplitBillingService splitBilling;
    @Autowired CancellationPenaltyService penalties;
    @Autowired ApartmentService apartments;
    @Autowired ApartmentTypeService apartmentTypes;
    @Autowired AppUserRepository users;

    @MockitoBean S3Service storage;

    @Test
    void settlesRefundAndDebtSeparatelyForEachPayer() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppUser agent = users.saveAndFlush(agent(suffix));
        var type = apartmentTypes.create(new ApartmentTypeRequest("Payer penalty type " + suffix, null, 2,
                new BigDecimal("100.00")));
        var room = apartments.create(new ApartmentRequest("Payer penalty room " + suffix, "Address", 1,
                type.apartmentTypeId()), agent.getEmail());
        LocalDate arrival = LocalDate.now(ZoneId.of("Europe/Sarajevo")).plusDays(1);
        // Half board: accommodation 200 + board 80 = 280; a late cancellation keeps 50 % = 140.
        Integer reservationId = reservations.create(new CreateReservationRequest(room.apartmentId(), arrival,
                arrival.plusDays(2), 2, 0, null, 3, null, null, null, List.of(), null, null), agent.getEmail())
                .reservationId();
        var company = splitBilling.addPayer(reservationId, new ReservationPayerRequest("Firma Penal d.o.o.",
                PayerType.COMPANY, "4400000000002", null, null, true));
        var guest = splitBilling.addPayer(reservationId, new ReservationPayerRequest("Gost Penal", PayerType.GUEST,
                null, null, null, false));
        splitBilling.assign(reservationId, new AssignChargesRequest(Map.of(
                ChargeCategory.ACCOMMODATION, company.payerId(), ChargeCategory.BOARD, guest.payerId())));
        var companyPayment = payments.record(reservationId, new RecordPaymentRequest(new BigDecimal("150.00"),
                "BANK-7", null, PaymentMethod.BANK_TRANSFER, company.payerId()), agent.getEmail());

        // Penalty shares: company 140 x 200/280 = 100, guest 140 x 80/280 = 40.
        CancellationQuoteResponse preview = penalties.quote(reservationId, ReservationStatus.CANCELLED);
        assertThat(preview.penaltyAmount()).isEqualByComparingTo("140.00");
        assertThat(line(preview, company.payerId()).penaltyShare()).isEqualByComparingTo("100.00");
        assertThat(line(preview, company.payerId()).refundDue()).isEqualByComparingTo("50.00");
        assertThat(line(preview, guest.payerId()).debt()).isEqualByComparingTo("40.00");
        assertThat(preview.refundDue()).isEqualByComparingTo("50.00");
        assertThat(preview.debt()).isEqualByComparingTo("40.00");

        reservations.changeStatus(reservationId, new ChangeReservationStatusRequest(ReservationStatus.CANCELLED,
                "Late cancellation", new BigDecimal("140.00")), agent.getEmail());
        var summary = payments.summary(reservationId);
        assertThat(summary.outstandingBalance()).isEqualByComparingTo("40.00");
        assertThat(summary.refundDue()).isEqualByComparingTo("50.00");
        assertThat(summary.retainedAmount()).isEqualByComparingTo("100.00");
        assertThat(summary.status()).isEqualTo(PaymentStatus.PARTIALLY_PAID);

        // The guest pays their share although the total already exceeds the penalty.
        assertThatThrownBy(() -> payments.record(reservationId, new RecordPaymentRequest(new BigDecimal("40.01"),
                null, null, PaymentMethod.CARD, guest.payerId()), agent.getEmail()))
                .hasMessageContaining("Gost Penal (40.00)");
        assertThatThrownBy(() -> payments.record(reservationId, new RecordPaymentRequest(new BigDecimal("10.00"),
                null, null, PaymentMethod.CASH), agent.getEmail()))
                .hasMessageContaining("Firma Penal d.o.o. owes nothing");
        payments.record(reservationId, new RecordPaymentRequest(new BigDecimal("40.00"), null, "Penalty share",
                PaymentMethod.CARD, guest.payerId()), agent.getEmail());

        // The company gets back exactly what it paid above its share.
        assertThatThrownBy(() -> payments.refund(reservationId, companyPayment.paymentId(),
                new RefundPaymentRequest(new BigDecimal("50.01"), "Too much", null), agent.getEmail()))
                .hasMessageContaining("refundable amount of 50.00 for Firma Penal d.o.o.");
        payments.refund(reservationId, companyPayment.paymentId(),
                new RefundPaymentRequest(new BigDecimal("50.00"), "Company overpaid its share", "RF-7"), agent.getEmail());

        var settled = payments.summary(reservationId);
        assertThat(settled.netPaid()).isEqualByComparingTo("140.00");
        assertThat(settled.outstandingBalance()).isEqualByComparingTo("0.00");
        assertThat(settled.refundDue()).isEqualByComparingTo("0.00");
        assertThat(settled.status()).isEqualTo(PaymentStatus.PAID);
        CancellationQuoteResponse closed = penalties.quote(reservationId, null);
        assertThat(closed.payers()).allSatisfy(payer -> {
            assertThat(payer.debt()).isEqualByComparingTo("0.00");
            assertThat(payer.refundDue()).isEqualByComparingTo("0.00");
        });
    }

    private static CancellationQuoteResponse.PayerSettlement line(CancellationQuoteResponse quote, Integer payerId) {
        return quote.payers().stream().filter(payer -> payerId.equals(payer.payerId())).findFirst().orElseThrow();
    }

    private static AppUser agent(String suffix) {
        AppUser user = new AppUser();
        user.setName("Payer");
        user.setSurname("Penalty");
        user.setJmbg(String.format("%013d", Integer.toUnsignedLong(suffix.hashCode()) % 10_000_000_000_000L));
        user.setPasswordHash("hash");
        user.setEmail("payer-penalty-" + suffix + "@example.invalid");
        user.setRole(UserRole.AGENT);
        user.setAddress("Address");
        user.setActive(true);
        return user;
    }
}
