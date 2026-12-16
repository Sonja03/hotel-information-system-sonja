package org.unibl.etf.blueStars.repositories;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.exceptions.DomainConflictException;
import org.unibl.etf.blueStars.models.entities.AppUser;
import org.unibl.etf.blueStars.models.enums.*;
import org.unibl.etf.blueStars.models.requests.*;
import org.unibl.etf.blueStars.models.responses.BillSplitResponse;
import org.unibl.etf.blueStars.services.*;
import org.unibl.etf.blueStars.services.interfaces.S3Service;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A company pays the room and board, the guest pays the extras; the demo receipt shows both shares. */
@SpringBootTest
@Transactional
class B21SplitBillingIntegrationTest {
    @Autowired SplitBillingService splitBilling;
    @Autowired PaymentService payments;
    @Autowired ReservationService reservations;
    @Autowired GuestService guests;
    @Autowired CheckInService checkIn;
    @Autowired CheckOutService checkOut;
    @Autowired DemoReceiptService receipts;
    @Autowired ApartmentService apartments;
    @Autowired ApartmentTypeService apartmentTypes;
    @Autowired AppUserRepository users;
    @Autowired ExtraServiceRepository extraServices;

    @MockitoBean S3Service storage;

    @Test
    void splitsTheBillByPayerAndRequiresEachShareBeforeTheReceipt() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppUser agent = users.saveAndFlush(agent(suffix));
        var type = apartmentTypes.create(new ApartmentTypeRequest("Split type " + suffix, null, 2,
                new BigDecimal("100.00")));
        var room = apartments.create(new ApartmentRequest("Split room " + suffix, "Split address", 1,
                type.apartmentTypeId()), agent.getEmail());
        int parking = extraServices.findByActiveTrueOrderByNameAsc().stream()
                .filter(item -> item.getName().equals("Parking")).findFirst().orElseThrow().getExtraServiceId();
        Integer reservationId = reservations.create(new CreateReservationRequest(room.apartmentId(), LocalDate.now(),
                LocalDate.now().plusDays(2), 1, 0, null, 2, null, null, null,
                List.of(new ExtraServiceSelectionRequest(parking, 1)), null, null), agent.getEmail()).reservationId();

        BillSplitResponse single = splitBilling.split(reservationId);
        assertThat(single.payers()).hasSize(1);
        assertThat(single.payers().get(0).payerId()).isNull();
        assertThat(single.total()).isEqualByComparingTo("250.00");

        var company = splitBilling.addPayer(reservationId, new ReservationPayerRequest("Firma Test d.o.o.",
                PayerType.COMPANY, "4400000000001", "racuni@firma.test", "Poslovna 1", true));
        var guest = splitBilling.addPayer(reservationId, new ReservationPayerRequest("Gost Test", PayerType.GUEST,
                null, null, null, false));
        assertThat(company.primary()).isTrue();
        assertThat(guest.primary()).isFalse();

        BillSplitResponse split = splitBilling.assign(reservationId, new AssignChargesRequest(Map.of(
                ChargeCategory.ACCOMMODATION, company.payerId(),
                ChargeCategory.BOARD, company.payerId(),
                ChargeCategory.EXTRAS, guest.payerId())));
        assertThat(split.charges().get(ChargeCategory.ACCOMMODATION)).isEqualByComparingTo("200.00");
        assertThat(split.charges().get(ChargeCategory.BOARD)).isEqualByComparingTo("30.00");
        assertThat(split.charges().get(ChargeCategory.EXTRAS)).isEqualByComparingTo("20.00");
        assertThat(balance(split, company.payerId()).due()).isEqualByComparingTo("230.00");
        assertThat(balance(split, guest.payerId()).due()).isEqualByComparingTo("20.00");
        assertThat(balance(split, guest.payerId()).categories()).containsExactly(ChargeCategory.EXTRAS);

        assertThatThrownBy(() -> payments.record(reservationId, new RecordPaymentRequest(new BigDecimal("30.00"),
                null, null, PaymentMethod.CASH, guest.payerId()), agent.getEmail()))
                .hasMessageContaining("open balance of Gost Test (20.00)");

        var companyPayment = payments.record(reservationId, new RecordPaymentRequest(new BigDecimal("230.00"),
                "BANK-1", null, PaymentMethod.BANK_TRANSFER, company.payerId()), agent.getEmail());
        assertThat(companyPayment.payerName()).isEqualTo("Firma Test d.o.o.");
        // Money taken without choosing a payer goes to the primary payer, so the company now paid too much.
        var unassigned = payments.record(reservationId, new RecordPaymentRequest(new BigDecimal("20.00"), null, null,
                PaymentMethod.CASH), agent.getEmail());
        BillSplitResponse wrong = splitBilling.split(reservationId);
        assertThat(wrong.balance()).isEqualByComparingTo("0.00");
        assertThat(wrong.settled()).isFalse();
        assertThat(balance(wrong, company.payerId()).balance()).isEqualByComparingTo("-20.00");

        guests.addToReservation(reservationId, new AddReservationGuestRequest(null, new GuestRequest(
                "split-" + suffix, true, null, "Gost", "Test", Gender.Female, null, LocalDate.of(1991, 2, 3),
                "Banja Luka", "Banja Luka", "Bosnia and Herzegovina", "Guest address", null, null, null, null, null,
                null, null, null), true), agent.getEmail());
        checkIn.checkIn(reservationId, agent.getEmail());
        checkOut.checkOut(reservationId, agent.getEmail());
        assertThatThrownBy(() -> receipts.generate(reservationId, agent.getEmail()))
                .isInstanceOf(DomainConflictException.class)
                .hasMessageContaining("Every payer must settle");

        payments.refund(reservationId, unassigned.paymentId(),
                new RefundPaymentRequest(new BigDecimal("20.00"), "Taken without payer", null), agent.getEmail());
        payments.record(reservationId, new RecordPaymentRequest(new BigDecimal("20.00"), null, "Parking",
                PaymentMethod.CARD, guest.payerId()), agent.getEmail());
        assertThat(splitBilling.split(reservationId).settled()).isTrue();

        var receipt = receipts.generate(reservationId, agent.getEmail()).receipt();
        assertThat(receipt.totalAmount()).isEqualByComparingTo("250.00");
        assertThat(receipt.payers()).extracting("name").containsExactly("Firma Test d.o.o.", "Gost Test");
        assertThat(receipt.payers().get(0).amount()).isEqualByComparingTo("230.00");
        try (PdfDocument document = new PdfDocument(new PdfReader(new ByteArrayInputStream(
                receipts.pdf(reservationId).content())))) {
            String text = PdfTextExtractor.getTextFromPage(document.getFirstPage());
            assertThat(text).contains("Raspodjela po platiocima", "Firma Test d.o.o. (4400000000001)",
                    "Dodatne usluge – 20.00 BAM");
        }
        assertThatThrownBy(() -> splitBilling.addPayer(reservationId, new ReservationPayerRequest("Late payer",
                PayerType.OTHER, null, null, null, false)))
                .hasMessageContaining("after a demo receipt");
    }

    private static BillSplitResponse.PayerBalance balance(BillSplitResponse split, Integer payerId) {
        return split.payers().stream().filter(payer -> payerId.equals(payer.payerId())).findFirst().orElseThrow();
    }

    private static AppUser agent(String suffix) {
        AppUser user = new AppUser();
        user.setName("Split");
        user.setSurname("Agent");
        user.setJmbg(String.format("%013d", Integer.toUnsignedLong(suffix.hashCode()) % 10_000_000_000_000L));
        user.setPasswordHash("hash");
        user.setEmail("split-agent-" + suffix + "@example.invalid");
        user.setRole(UserRole.AGENT);
        user.setAddress("Split address");
        user.setActive(true);
        return user;
    }
}
