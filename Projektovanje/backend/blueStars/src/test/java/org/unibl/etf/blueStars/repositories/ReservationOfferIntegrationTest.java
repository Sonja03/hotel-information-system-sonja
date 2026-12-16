package org.unibl.etf.blueStars.repositories;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.models.entities.AppUser;
import org.unibl.etf.blueStars.models.entities.Promotion;
import org.unibl.etf.blueStars.models.entities.Voucher;
import org.unibl.etf.blueStars.models.enums.DiscountType;
import org.unibl.etf.blueStars.models.enums.PaymentMethod;
import org.unibl.etf.blueStars.models.enums.PaymentType;
import org.unibl.etf.blueStars.models.enums.ReservationStatus;
import org.unibl.etf.blueStars.models.enums.UserRole;
import org.unibl.etf.blueStars.models.requests.ApartmentRequest;
import org.unibl.etf.blueStars.models.requests.ApartmentTypeRequest;
import org.unibl.etf.blueStars.models.requests.CreateReservationRequest;
import org.unibl.etf.blueStars.models.requests.ChangeReservationStatusRequest;
import org.unibl.etf.blueStars.models.requests.ExtraServiceSelectionRequest;
import org.unibl.etf.blueStars.models.requests.JoinReservationWaitlistRequest;
import org.unibl.etf.blueStars.models.requests.RecordPaymentRequest;
import org.unibl.etf.blueStars.models.requests.RefundPaymentRequest;
import org.unibl.etf.blueStars.models.requests.UpdateReservationStayRequest;
import org.unibl.etf.blueStars.services.ApartmentService;
import org.unibl.etf.blueStars.services.ApartmentTypeService;
import org.unibl.etf.blueStars.services.PaymentService;
import org.unibl.etf.blueStars.services.ReservationPricingService;
import org.unibl.etf.blueStars.services.ReservationService;
import org.unibl.etf.blueStars.services.ReservationWaitlistService;
import org.unibl.etf.blueStars.services.interfaces.S3Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class ReservationOfferIntegrationTest {
    @Autowired ReservationService reservationService;
    @Autowired ReservationWaitlistService reservationWaitlistService;
    @Autowired ReservationPricingService reservationPricingService;
    @Autowired PaymentService paymentService;
    @Autowired ApartmentService apartmentService;
    @Autowired ApartmentTypeService apartmentTypeService;
    @Autowired AppUserRepository appUserRepository;
    @Autowired RatePlanRepository ratePlanRepository;
    @Autowired StayPackageRepository stayPackageRepository;
    @Autowired ExtraServiceRepository extraServiceRepository;
    @Autowired PromotionRepository promotionRepository;
    @Autowired VoucherRepository voucherRepository;
    @Autowired JdbcTemplate jdbcTemplate;

    @MockitoBean S3Service s3Service;

    @Test
    void snapshotsAllOfferPartsAndConfirmsOnlyAfterTheRequiredDeposit() {
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        AppUser agent = agent(suffix);
        var type = apartmentTypeService.create(new ApartmentTypeRequest(
                "Offer type " + suffix, null, 3, new BigDecimal("100.00")));
        var apartment = apartmentService.create(new ApartmentRequest(
                "Offer apartment " + suffix, "Offer address", 1, type.apartmentTypeId()), agent.getEmail());

        Promotion promotion = new Promotion();
        promotion.setCode("PROMO" + suffix);
        promotion.setDiscountType(DiscountType.FIXED);
        promotion.setValue(new BigDecimal("20.00"));
        promotion.setActive(true);
        promotionRepository.saveAndFlush(promotion);

        Voucher voucher = new Voucher();
        voucher.setCode("VOUCHER" + suffix);
        voucher.setAmount(new BigDecimal("30.00"));
        voucher.setActive(true);
        voucherRepository.saveAndFlush(voucher);

        int breakfastPlanId = ratePlanRepository.findByActiveTrueOrderByNameAsc().stream()
                .filter(item -> item.getBoardType().name().equals("BED_AND_BREAKFAST"))
                .findFirst().orElseThrow().getRatePlanId();
        int packageId = stayPackageRepository.findByActiveTrueOrderByNameAsc().stream()
                .filter(item -> item.getName().equals("Vikend paket"))
                .findFirst().orElseThrow().getStayPackageId();
        int parkingId = extraServiceRepository.findByActiveTrueOrderByNameAsc().stream()
                .filter(item -> item.getName().equals("Parking"))
                .findFirst().orElseThrow().getExtraServiceId();

        LocalDate checkIn = LocalDate.now().plusDays(14);
        var request = new CreateReservationRequest(
                apartment.apartmentId(), checkIn, checkIn.plusDays(3),
                2, 1, new BigDecimal("100.00"), breakfastPlanId, packageId,
                promotion.getCode(), voucher.getCode(),
                List.of(new ExtraServiceSelectionRequest(parkingId, 1)),
                new BigDecimal("100.00"), "Offer integration test");
        assertThat(reservationService.quote(request).totalDue()).isEqualByComparingTo("385.00");
        assertThat(voucher.getRedeemedReservation()).isNull();
        var created = reservationService.create(request, agent.getEmail());

        var pricing = reservationPricingService.pricing(reservationService.requireEntity(created.reservationId()));
        assertThat(created.status()).isEqualTo(ReservationStatus.PENDING_DEPOSIT);
        assertThat(pricing.accommodationTotal()).isEqualByComparingTo("300.00");
        assertThat(pricing.boardTotal()).isEqualByComparingTo("45.00");
        assertThat(pricing.extrasTotal()).isEqualByComparingTo("30.00");
        assertThat(pricing.totalDue()).isEqualByComparingTo("385.00");
        assertThat(voucherRepository.findById(voucher.getVoucherId()).orElseThrow().getRedeemedReservation()
                .getReservationId()).isEqualTo(created.reservationId());

        paymentService.record(created.reservationId(),
                new RecordPaymentRequest(new BigDecimal("40.00"), "DEP1-" + suffix, "Deposit"), agent.getEmail());
        assertThat(reservationService.findById(created.reservationId()).status())
                .isEqualTo(ReservationStatus.PENDING_DEPOSIT);
        paymentService.record(created.reservationId(),
                new RecordPaymentRequest(new BigDecimal("60.00"), "DEP2-" + suffix, "Deposit"), agent.getEmail());

        assertThat(reservationService.findById(created.reservationId()).status())
                .isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(paymentService.summary(created.reservationId()).totalDue()).isEqualByComparingTo("385.00");

        assertThatThrownBy(() -> jdbcTemplate.update("""
                insert into efikas.payment
                    ("ReservationId", "Type", "Amount", "Reason", "RecordedBy")
                values (?, 'PAYMENT', 285.01, 'Direct overpayment', ?)
                """, created.reservationId(), agent.getUserId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("cannot exceed");
    }

    @Test
    void amendsActiveReservationAndTracksPartialAndFinalRefundAfterCancellation() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppUser agent = agent(suffix);
        String email = agent.getEmail();
        var type = apartmentTypeService.create(new ApartmentTypeRequest(
                "Amend type " + suffix, null, 3, new BigDecimal("100.00")));
        var firstRoom = apartmentService.create(new ApartmentRequest(
                "Room A " + suffix, "Offer address", 1, type.apartmentTypeId()), email);
        var nextRoom = apartmentService.create(new ApartmentRequest(
                "Room B " + suffix, "Offer address", 1, type.apartmentTypeId()), email);
        LocalDate arrival = LocalDate.now().plusDays(10);
        var waiting = reservationWaitlistService.join(new JoinReservationWaitlistRequest(
                arrival, arrival.plusDays(2), 2, 0, "Test guest", null, "wait@example.invalid", null), email);
        var request = new CreateReservationRequest(firstRoom.apartmentId(), arrival, arrival.plusDays(2),
                2, 0, new BigDecimal("100.00"), 1, null, null, null, List.of(), null, null,
                new BigDecimal("200.00"), null, null, waiting.id());
        assertThat(reservationService.quote(request).totalDue()).isEqualByComparingTo("200.00");
        assertThat(reservationWaitlistService.list(false)).extracting("id").contains(waiting.id());
        var booking = reservationService.create(request, email);
        assertThat(reservationWaitlistService.find(waiting.id()).reservationId()).isEqualTo(booking.reservationId());
        assertThat(reservationWaitlistService.list(false)).extracting("id").doesNotContain(waiting.id());
        var updated = reservationService.updateStay(booking.reservationId(), new UpdateReservationStayRequest(
                arrival.plusDays(4), arrival.plusDays(1), nextRoom.apartmentId(), "Guest requested a change",
                booking.version()), email);
        assertThat(updated.apartmentId()).isEqualTo(nextRoom.apartmentId());
        assertThat(updated.totalPrice()).isEqualByComparingTo("300.00");
        assertThat(reservationService.quote(new CreateReservationRequest(
                firstRoom.apartmentId(), arrival, arrival.plusDays(2), 2, null, null)).totalDue())
                .isEqualByComparingTo("200.00");

        var payment = paymentService.record(booking.reservationId(),
                new RecordPaymentRequest(new BigDecimal("90.00"), null, null, PaymentMethod.CARD), email);
        reservationService.changeStatus(booking.reservationId(),
                new ChangeReservationStatusRequest(ReservationStatus.CANCELLED, "Guest cancelled"), email);
        assertThat(paymentService.summary(booking.reservationId()).outstandingBalance()).isEqualByComparingTo("0");
        assertThat(paymentService.summary(booking.reservationId()).refundDue()).isEqualByComparingTo("90.00");

        var partial = paymentService.refund(booking.reservationId(), payment.paymentId(),
                new RefundPaymentRequest(new BigDecimal("25.00"), "Partial refund", "REF1"), email);
        assertThat(partial.type()).isEqualTo(PaymentType.REFUND);
        assertThat(partial.method()).isEqualTo(PaymentMethod.CARD);
        assertThat(partial.amount()).isEqualByComparingTo("-25.00");
        assertThat(paymentService.summary(booking.reservationId()).refundDue()).isEqualByComparingTo("65.00");
        paymentService.refund(booking.reservationId(), payment.paymentId(),
                new RefundPaymentRequest(new BigDecimal("65.00"), "Remaining refund", "REF2"), email);
        assertThat(paymentService.summary(booking.reservationId()).refundDue()).isEqualByComparingTo("0.00");
        assertThatThrownBy(() -> paymentService.refund(booking.reservationId(), payment.paymentId(),
                new RefundPaymentRequest(new BigDecimal("0.01"), "Duplicate refund", null), email))
                .hasMessageContaining("cannot exceed the remaining payment");
    }

    @Test
    void releasesRoomAndVoucherAfterDepositDeadlineExpires() {
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        AppUser agent = agent(suffix);
        var type = apartmentTypeService.create(new ApartmentTypeRequest(
                "Expired type " + suffix, null, 2, new BigDecimal("100.00")));
        var apartment = apartmentService.create(new ApartmentRequest(
                "Expired room " + suffix, "Offer address", 1, type.apartmentTypeId()), agent.getEmail());
        Voucher voucher = new Voucher();
        voucher.setCode("EXPIRE" + suffix);
        voucher.setAmount(new BigDecimal("15.00"));
        voucher.setActive(true);
        voucherRepository.saveAndFlush(voucher);
        LocalDate arrival = LocalDate.now().plusDays(5);
        var booking = reservationService.create(new CreateReservationRequest(
                apartment.apartmentId(), arrival, arrival.plusDays(2), 2, 0, null, 1, null, null,
                voucher.getCode(), List.of(), new BigDecimal("100.00"), null), agent.getEmail());
        paymentService.record(booking.reservationId(),
                new RecordPaymentRequest(new BigDecimal("25.00"), null, null), agent.getEmail());
        reservationService.requireEntity(booking.reservationId()).setDepositDueAt(Instant.now().minusSeconds(1));

        reservationService.expireDueDeposits();

        assertThat(reservationService.findById(booking.reservationId()).status()).isEqualTo(ReservationStatus.EXPIRED);
        assertThat(reservationService.statusHistory(booking.reservationId())).extracting("status")
                .containsExactly(ReservationStatus.EXPIRED, ReservationStatus.PENDING_DEPOSIT);
        assertThat(paymentService.summary(booking.reservationId()).refundDue()).isEqualByComparingTo("25.00");
        assertThat(reservationService.quote(new CreateReservationRequest(
                apartment.apartmentId(), arrival, arrival.plusDays(2), 2, 0, null, 1, null, null,
                voucher.getCode(), List.of(), null, null)).totalDue()).isEqualByComparingTo("185.00");
    }

    private AppUser agent(String suffix) {
        AppUser user = new AppUser();
        user.setName("Offer");
        user.setSurname("Agent");
        user.setJmbg(String.format("%013d", Integer.toUnsignedLong(suffix.hashCode()) % 10_000_000_000_000L));
        user.setPasswordHash("not-a-real-password-hash");
        user.setEmail("offer-agent-" + suffix.toLowerCase() + "@example.invalid");
        user.setRole(UserRole.AGENT);
        user.setAddress("Offer test address");
        user.setActive(true);
        return appUserRepository.saveAndFlush(user);
    }
}
