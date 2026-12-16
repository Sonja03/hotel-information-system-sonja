package org.unibl.etf.blueStars.repositories;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.models.entities.AppUser;
import org.unibl.etf.blueStars.models.enums.GuestEmailChannel;
import org.unibl.etf.blueStars.models.enums.GuestEmailStatus;
import org.unibl.etf.blueStars.models.enums.ReservationOfferStatus;
import org.unibl.etf.blueStars.models.enums.UserRole;
import org.unibl.etf.blueStars.models.requests.*;
import org.unibl.etf.blueStars.services.ApartmentService;
import org.unibl.etf.blueStars.services.ApartmentTypeService;
import org.unibl.etf.blueStars.services.ReservationOfferService;
import org.unibl.etf.blueStars.services.guestmail.GuestMailSender;
import org.unibl.etf.blueStars.services.interfaces.S3Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/** A failed delivery is stored with its error and does not mark the offer as sent. */
@SpringBootTest
@Transactional
class B19GuestEmailFailureIntegrationTest {
    @Autowired ReservationOfferService offerService;
    @Autowired ApartmentService apartmentService;
    @Autowired ApartmentTypeService apartmentTypeService;
    @Autowired AppUserRepository appUserRepository;

    @MockitoBean S3Service s3Service;
    @MockitoBean GuestMailSender guestMailSender;

    @Test
    void keepsTheFailedAttemptAndLeavesTheOfferUnsent() {
        when(guestMailSender.send(anyString(), anyString(), anyString())).thenReturn(new GuestMailSender.Delivery(
                GuestEmailChannel.SMTP, GuestEmailStatus.FAILED, "Connection refused"));
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppUser user = new AppUser();
        user.setName("Mail");
        user.setSurname("Agent");
        user.setJmbg(String.format("%013d", Integer.toUnsignedLong(suffix.hashCode()) % 10_000_000_000_000L));
        user.setPasswordHash("not-a-real-password-hash");
        user.setEmail("mail-agent-" + suffix + "@example.invalid");
        user.setRole(UserRole.AGENT);
        user.setAddress("Mail test address");
        user.setActive(true);
        user = appUserRepository.saveAndFlush(user);
        var type = apartmentTypeService.create(new ApartmentTypeRequest("Mail type " + suffix, null, 2,
                new BigDecimal("90.00")));
        var room = apartmentService.create(new ApartmentRequest("Mail room " + suffix, "Mail address", 1,
                type.apartmentTypeId()), user.getEmail());
        LocalDate arrival = LocalDate.now().plusDays(12);
        var offer = offerService.create(new CreateReservationOfferRequest("Test Gost", "gost@example.test", null,
                null, Instant.now().plus(1, ChronoUnit.DAYS), null, List.of(new OfferOptionRequest(null,
                new CreateReservationRequest(room.apartmentId(), arrival, arrival.plusDays(1), 1, 0, null, 1, null,
                        null, null, List.of(), null, null)))), user.getEmail());

        var result = offerService.send(offer.offerId(), user.getEmail());

        assertThat(result.status()).isEqualTo(ReservationOfferStatus.DRAFT);
        assertThat(result.lastEmail().status()).isEqualTo(GuestEmailStatus.FAILED);
        assertThat(result.lastEmail().errorMessage()).isEqualTo("Connection refused");
        assertThat(offerService.emails(offer.offerId())).hasSize(1);
    }
}
