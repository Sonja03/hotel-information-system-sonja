package org.unibl.etf.blueStars.repositories;

import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetup;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.exceptions.DomainConflictException;
import org.unibl.etf.blueStars.models.entities.AppUser;
import org.unibl.etf.blueStars.models.enums.*;
import org.unibl.etf.blueStars.models.requests.*;
import org.unibl.etf.blueStars.models.responses.ReservationOfferResponse;
import org.unibl.etf.blueStars.models.responses.errors.ApiErrorCode;
import org.unibl.etf.blueStars.services.*;
import org.unibl.etf.blueStars.services.interfaces.S3Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Saved offers with several options, e-mail delivery to a local SMTP server and
 * conversion into a reservation with a fresh price and availability check.
 * All guests, addresses and amounts are synthetic.
 */
@SpringBootTest
@Transactional
@TestPropertySource(properties = {
        "bluestars.guest-mail.mode=smtp",
        "bluestars.guest-mail.from=recepcija@bluestars.test",
        "spring.mail.host=127.0.0.1",
        "spring.mail.port=3925"
})
class B19ReservationOfferWorkflowIntegrationTest {
    @RegisterExtension
    static GreenMailExtension smtp = new GreenMailExtension(new ServerSetup(3925, "127.0.0.1", ServerSetup.PROTOCOL_SMTP))
            .withConfiguration(GreenMailConfiguration.aConfig().withDisabledAuthentication());

    @Autowired ReservationOfferService offerService;
    @Autowired ReservationService reservationService;
    @Autowired ReservationEmailService reservationEmailService;
    @Autowired ApartmentService apartmentService;
    @Autowired ApartmentTypeService apartmentTypeService;
    @Autowired AppUserRepository appUserRepository;
    @Autowired JdbcTemplate jdbcTemplate;
    @jakarta.persistence.PersistenceContext jakarta.persistence.EntityManager entityManager;

    @MockitoBean S3Service s3Service;

    @Test
    void savesOptionsSendsTheOfferAndConvertsTheAcceptedOption() throws Exception {
        Fixture f = fixture();
        LocalDate arrival = LocalDate.now().plusDays(20);
        ReservationOfferResponse offer = offerService.create(new CreateReservationOfferRequest(
                "Ana Testić", "ana.testic@example.test", null, BookingSource.EMAIL, Instant.now().plus(3, ChronoUnit.DAYS),
                "Inquiry by e-mail", List.of(
                new OfferOptionRequest("Samo noćenje", booking(f.room(), arrival, 1, null)),
                new OfferOptionRequest("Polupansion", booking(f.room(), arrival, 3, null)))), f.email());

        assertThat(offer.status()).isEqualTo(ReservationOfferStatus.DRAFT);
        assertThat(offer.options()).extracting("optionNumber").containsExactly(1, 2);
        assertThat(offer.options().get(0).quotedTotal()).isEqualByComparingTo("200.00");
        assertThat(offer.options().get(1).quotedTotal()).isEqualByComparingTo("280.00");
        // A saved offer does not hold the room.
        assertThat(reservationService.isBookable(f.room(), arrival, arrival.plusDays(2), null)).isTrue();

        ReservationOfferResponse sent = offerService.send(offer.offerId(), f.email());
        assertThat(sent.status()).isEqualTo(ReservationOfferStatus.SENT);
        assertThat(sent.lastEmail().status()).isEqualTo(GuestEmailStatus.SENT);
        assertThat(sent.lastEmail().channel()).isEqualTo(GuestEmailChannel.SMTP);
        MimeMessage[] received = smtp.getReceivedMessages();
        assertThat(received).hasSize(1);
        assertThat(received[0].getAllRecipients()[0].toString()).isEqualTo("ana.testic@example.test");
        assertThat(received[0].getSubject()).contains(offer.offerCode());
        String body = GreenMailUtil.getBody(received[0]);
        assertThat(body).contains("Opcija 2").contains("280.00 BAM");

        ReservationOfferResponse accepted = offerService.accept(offer.offerId(),
                new AcceptOfferRequest(offer.options().get(1).optionId(), null), f.email());
        assertThat(accepted.status()).isEqualTo(ReservationOfferStatus.ACCEPTED);
        assertThat(accepted.acceptedOptionId()).isEqualTo(offer.options().get(1).optionId());
        var reservation = reservationService.findById(accepted.reservationId());
        assertThat(reservation.totalPrice()).isEqualByComparingTo("280.00");
        assertThat(reservation.contact().getHolderName()).isEqualTo("Ana Testić");
        assertThat(reservation.contact().getSource()).isEqualTo(BookingSource.EMAIL);
        assertThatThrownBy(() -> offerService.accept(offer.offerId(),
                new AcceptOfferRequest(offer.options().get(0).optionId(), null), f.email()))
                .hasMessageContaining("closed");

        var confirmation = reservationEmailService.sendConfirmation(accepted.reservationId(), f.email());
        assertThat(confirmation.status()).isEqualTo(GuestEmailStatus.SENT);
        assertThat(confirmation.subject()).contains(reservation.confirmationCode());
        assertThat(smtp.getReceivedMessages()).hasSize(2);
        assertThat(reservationEmailService.emails(accepted.reservationId())).hasSize(1);
    }

    @Test
    void refusesAStalePriceOrATakenRoomAndAllowsANewOption() {
        Fixture f = fixture();
        LocalDate arrival = LocalDate.now().plusDays(25);
        ReservationOfferResponse offer = offerService.create(new CreateReservationOfferRequest(
                "Marko Primjer", null, "+387 66 000 222", null, Instant.now().plus(2, ChronoUnit.DAYS), null,
                List.of(new OfferOptionRequest(null, withContact(booking(f.room(), arrival, 1, null))))), f.email());
        assertThat(offerService.find(offer.offerId()).options().get(0).booking().contact().holderName())
                .isEqualTo("Marko Primjer");
        jdbcTemplate.update("update efikas.apartment_type set \"DefaultNightlyRate\" = 120 where \"ApartmentTypeId\" = ?",
                f.typeId());
        entityManager.clear();

        assertThatThrownBy(() -> offerService.accept(offer.offerId(),
                new AcceptOfferRequest(offer.options().get(0).optionId(), null), f.email()))
                .isInstanceOf(DomainConflictException.class)
                .satisfies(ex -> assertThat(((DomainConflictException) ex).getCode())
                        .isEqualTo(ApiErrorCode.RESERVATION_PRICE_CHANGED));
        assertThat(offerService.find(offer.offerId()).status()).isEqualTo(ReservationOfferStatus.DRAFT);

        ReservationOfferResponse requoted = offerService.addOption(offer.offerId(),
                new OfferOptionRequest("Nova cijena", booking(f.room(), arrival, 1, null)), f.email());
        assertThat(requoted.options().get(1).quotedTotal()).isEqualByComparingTo("240.00");

        reservationService.create(booking(f.room(), arrival.plusDays(1), 1, null), f.email());
        assertThatThrownBy(() -> offerService.accept(offer.offerId(),
                new AcceptOfferRequest(requoted.options().get(1).optionId(), null), f.email()))
                .isInstanceOf(DomainConflictException.class)
                .satisfies(ex -> assertThat(((DomainConflictException) ex).getCode())
                        .isEqualTo(ApiErrorCode.RESERVATION_UNAVAILABLE));
        assertThatThrownBy(() -> offerService.send(offer.offerId(), f.email()))
                .hasMessageContaining("e-mail address");
    }

    @Test
    void expiresAfterTheValidityDateAndCanBeReopened() {
        Fixture f = fixture();
        LocalDate arrival = LocalDate.now().plusDays(30);
        ReservationOfferResponse offer = offerService.create(new CreateReservationOfferRequest(
                "Iva Rok", "iva.rok@example.test", null, null, Instant.now().plus(1, ChronoUnit.DAYS), null,
                List.of(new OfferOptionRequest(null, booking(f.room(), arrival, 1, null)))), f.email());
        assertThatThrownBy(() -> offerService.create(new CreateReservationOfferRequest(
                "Iva Rok", "iva.rok@example.test", null, null, arrival.plusDays(5).atStartOfDay()
                .toInstant(java.time.ZoneOffset.UTC), null,
                List.of(new OfferOptionRequest(null, booking(f.room(), arrival, 1, null)))), f.email()))
                .hasMessageContaining("no later than the arrival day");

        jdbcTemplate.update("update efikas.reservation_offer set \"ValidUntil\" = now() - interval '1 minute' "
                + "where \"ReservationOfferId\" = ?", offer.offerId());
        entityManager.clear();
        assertThat(offerService.find(offer.offerId()).lapsed()).isTrue();
        assertThat(offerService.expireLapsedOffers()).isGreaterThanOrEqualTo(1);
        assertThat(offerService.find(offer.offerId()).status()).isEqualTo(ReservationOfferStatus.EXPIRED);
        assertThatThrownBy(() -> offerService.accept(offer.offerId(),
                new AcceptOfferRequest(offer.options().get(0).optionId(), null), f.email()))
                .hasMessageContaining("closed");

        ReservationOfferResponse reopened = offerService.updateValidity(offer.offerId(),
                new UpdateOfferValidityRequest(Instant.now().plus(2, ChronoUnit.DAYS)), f.email());
        assertThat(reopened.status()).isEqualTo(ReservationOfferStatus.DRAFT);
        assertThat(offerService.list("iva.rok", null, org.springframework.data.domain.PageRequest.of(0, 10))
                .content()).extracting("offerId").contains(offer.offerId());
    }

    @Test
    void refusesAnOfferWhoseArrivalDateHasPassedEvenWithAnExtendedValidity() {
        Fixture f = fixture();
        LocalDate arrival = LocalDate.now().plusDays(3);
        ReservationOfferResponse offer = offerService.create(new CreateReservationOfferRequest(
                "Late Gost", "late.gost@example.test", null, null, Instant.now().plus(1, ChronoUnit.DAYS), null,
                List.of(new OfferOptionRequest(null, booking(f.room(), arrival, 1, null)))), f.email());
        Integer optionId = offer.options().get(0).optionId();
        // Time passes: the stay would have started yesterday while the offer was still being extended.
        jdbcTemplate.update("update efikas.reservation_offer_option set \"CheckInDate\" = current_date - 1, "
                + "\"CheckOutDate\" = current_date + 1 where \"ReservationOfferOptionId\" = ?", optionId);
        jdbcTemplate.update("update efikas.reservation_offer set \"ValidUntil\" = now() + interval '2 days' "
                + "where \"ReservationOfferId\" = ?", offer.offerId());
        entityManager.clear();

        assertThat(offerService.find(offer.offerId()).lapsed()).isTrue();
        assertThat(offerService.find(offer.offerId()).options().get(0).arrivalPassed()).isTrue();
        assertThatThrownBy(() -> offerService.accept(offer.offerId(), new AcceptOfferRequest(optionId, null), f.email()))
                .isInstanceOf(DomainConflictException.class)
                .hasMessageContaining("arrival date of option 1 has passed");
        assertThatThrownBy(() -> offerService.updateValidity(offer.offerId(),
                new UpdateOfferValidityRequest(Instant.now().plus(1, ChronoUnit.DAYS)), f.email()))
                .hasMessageContaining("arrival dates of all options have passed");
        assertThatThrownBy(() -> offerService.send(offer.offerId(), f.email()))
                .hasMessageContaining("arrival dates of all options have passed");
        assertThatThrownBy(() -> offerService.addOption(offer.offerId(), new OfferOptionRequest(null,
                booking(f.room(), LocalDate.now().minusDays(1), 1, null)), f.email()))
                .hasMessageContaining("arrival date cannot be in the past");

        assertThat(offerService.expireLapsedOffers()).isGreaterThanOrEqualTo(1);
        var expired = offerService.find(offer.offerId());
        assertThat(expired.status()).isEqualTo(ReservationOfferStatus.EXPIRED);
        assertThat(expired.closeReason()).isEqualTo("The arrival dates of all options have passed.");
        assertThat(jdbcTemplate.queryForObject("select count(*) from efikas.reservation_offer where "
                + "\"ReservationOfferId\" = ? and \"ReservationId\" is not null", Integer.class, offer.offerId())).isZero();
    }

    @Test
    void validityCannotOutlastTheLatestArrival() {
        Fixture f = fixture();
        LocalDate arrival = LocalDate.now().plusDays(4);
        ReservationOfferResponse offer = offerService.create(new CreateReservationOfferRequest(
                "Rok Gost", "rok.gost@example.test", null, null, Instant.now().plus(1, ChronoUnit.DAYS), null,
                List.of(new OfferOptionRequest(null, booking(f.room(), arrival, 1, null)))), f.email());
        assertThatThrownBy(() -> offerService.updateValidity(offer.offerId(),
                new UpdateOfferValidityRequest(Instant.now().plus(10, ChronoUnit.DAYS)), f.email()))
                .hasMessageContaining("no later than the arrival day");
        assertThat(offerService.updateValidity(offer.offerId(),
                new UpdateOfferValidityRequest(Instant.now().plus(2, ChronoUnit.DAYS)), f.email()).status())
                .isEqualTo(ReservationOfferStatus.DRAFT);
    }

    private static CreateReservationRequest booking(Integer room, LocalDate arrival, int ratePlanId, BigDecimal deposit) {
        return new CreateReservationRequest(room, arrival, arrival.plusDays(2), 2, 0, null, ratePlanId, null, null,
                null, List.of(), deposit, null);
    }

    private static CreateReservationRequest withContact(CreateReservationRequest booking) {
        return new CreateReservationRequest(booking.apartmentId(), booking.checkInDate(), booking.checkOutDate(),
                booking.adultCount(), booking.childCount(), null, booking.ratePlanId(), null, null, null, List.of(),
                null, null, null, new BookingContactRequest(BookingSource.PHONE, "Marko Primjer", "+387 66 000 222",
                null, null, null, null, null, null, null), null, null);
    }

    private Fixture fixture() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppUser user = new AppUser();
        user.setName("Offer");
        user.setSurname("Agent");
        user.setJmbg(String.format("%013d", Integer.toUnsignedLong(suffix.hashCode()) % 10_000_000_000_000L));
        user.setPasswordHash("not-a-real-password-hash");
        user.setEmail("offer-flow-" + suffix + "@example.invalid");
        user.setRole(UserRole.AGENT);
        user.setAddress("Offer test address");
        user.setActive(true);
        user = appUserRepository.saveAndFlush(user);
        var type = apartmentTypeService.create(new ApartmentTypeRequest(
                "Offer flow type " + suffix, null, 2, new BigDecimal("100.00")));
        var room = apartmentService.create(new ApartmentRequest(
                "Offer room " + suffix, "Offer address", 1, type.apartmentTypeId()), user.getEmail());
        return new Fixture(user.getEmail(), type.apartmentTypeId(), room.apartmentId());
    }

    private record Fixture(String email, Integer typeId, Integer room) {
    }
}
