package org.unibl.etf.blueStars.services.guestmail;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.models.entities.*;
import org.unibl.etf.blueStars.models.enums.GuestEmailKind;
import org.unibl.etf.blueStars.models.responses.GuestEmailResponse;
import org.unibl.etf.blueStars.models.responses.ReservationPricingResponse;
import org.unibl.etf.blueStars.repositories.GuestEmailRepository;
import org.unibl.etf.blueStars.repositories.HotelProfileRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** Writes guest e-mails for offers and confirmations and records every delivery attempt. */
@Service
@RequiredArgsConstructor
public class GuestEmailService {
    private static final ZoneId HOTEL_ZONE = ZoneId.of("Europe/Sarajevo");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy.");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy. 'u' HH:mm");
    private static final String CURRENCY = "BAM";

    private final GuestMailSender sender;
    private final GuestEmailRepository guestEmailRepository;
    private final HotelProfileRepository hotelProfileRepository;

    @Transactional
    public GuestEmail deliver(GuestEmailKind kind, ReservationOffer offer, Reservation reservation, String recipient,
                              Message message, AppUser actor) {
        GuestMailSender.Delivery delivery = sender.send(recipient, message.subject(), message.body());
        GuestEmail email = new GuestEmail();
        email.setKind(kind);
        email.setOffer(offer);
        email.setReservation(reservation);
        email.setRecipient(recipient);
        email.setSubject(message.subject());
        email.setBody(message.body());
        email.setChannel(delivery.channel());
        email.setStatus(delivery.status());
        email.setErrorMessage(delivery.error());
        email.setSentBy(actor);
        return guestEmailRepository.save(email);
    }

    @Transactional(readOnly = true)
    public List<GuestEmailResponse> forOffer(Integer offerId) {
        return guestEmailRepository.findByOfferReservationOfferIdOrderByCreatedAtDescGuestEmailIdDesc(offerId)
                .stream().map(GuestEmailResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<GuestEmailResponse> forReservation(Integer reservationId) {
        return guestEmailRepository.findByReservationReservationIdOrderByCreatedAtDescGuestEmailIdDesc(reservationId)
                .stream().map(GuestEmailResponse::from).toList();
    }

    public Message offerMessage(ReservationOffer offer, List<OptionText> options) {
        String hotel = hotelName();
        StringBuilder body = new StringBuilder()
                .append("Poštovani/a ").append(offer.getGuestName()).append(",\n\n")
                .append("zahvaljujemo na upitu. U nastavku je ponuda smještaja hotela ").append(hotel)
                .append(" (broj ponude ").append(offer.getOfferCode()).append(").\n\n");
        for (OptionText option : options) {
            ReservationPricingResponse price = option.pricing();
            body.append("Opcija ").append(option.number());
            if (option.label() != null) {
                body.append(" – ").append(option.label());
            }
            body.append('\n')
                    .append("  Smještaj: ").append(option.roomTypeName()).append('\n')
                    .append("  Termin: ").append(DATE.format(option.checkIn())).append(" – ")
                    .append(DATE.format(option.checkOut())).append(" (").append(nights(option.checkIn(), option.checkOut()))
                    .append(" noćenja)\n")
                    .append("  Gosti: ").append(option.adults()).append(" odraslih");
            if (option.children() > 0) {
                body.append(", ").append(option.children()).append(" djece");
            }
            body.append('\n').append("  Tarifa: ").append(price.ratePlanName()).append('\n');
            if (price.packageName() != null) {
                body.append("  Paket: ").append(price.packageName()).append('\n');
            }
            price.extraServices().forEach(extra -> body.append("  Dodatno: ").append(extra.serviceName())
                    .append(" × ").append(extra.quantity()).append('\n'));
            if (price.promotionDiscount().signum() > 0 || price.voucherAmount().signum() > 0) {
                body.append("  Popust: ").append(money(price.promotionDiscount().add(price.voucherAmount()))).append('\n');
            }
            body.append("  Ukupno: ").append(money(price.totalDue())).append('\n');
            if (price.depositRequired().signum() > 0) {
                body.append("  Depozit za potvrdu: ").append(money(price.depositRequired())).append('\n');
            }
            body.append('\n');
        }
        body.append("Ponuda važi do ").append(DATE_TIME.format(offer.getValidUntil().atZone(HOTEL_ZONE)))
                .append(". Smještaj nije rezervisan dok ponudu ne potvrdite; cijenu i raspoloživost ")
                .append("provjeravamo ponovo u trenutku potvrde.\n\n")
                .append("Za potvrdu odgovorite na ovu poruku i navedite broj opcije.\n\n")
                .append("Srdačan pozdrav,\nRecepcija ").append(hotel).append('\n');
        return new Message("Ponuda smještaja " + offer.getOfferCode() + " – " + hotel, body.toString());
    }

    public Message confirmationMessage(Reservation reservation, ReservationPricingResponse price,
                                       BigDecimal netPaid, String cancellationTerms) {
        String hotel = hotelName();
        String guest = reservation.getContact() == null || reservation.getContact().getHolderName() == null
                ? "gost" : reservation.getContact().getHolderName();
        StringBuilder body = new StringBuilder()
                .append("Poštovani/a ").append(guest).append(",\n\n")
                .append("potvrđujemo Vašu rezervaciju u hotelu ").append(hotel).append(".\n\n")
                .append("Broj potvrde: ").append(reservation.getConfirmationCode()).append('\n')
                .append("Smještaj: ").append(reservation.getApartmentTypeSnapshot().getName()).append('\n')
                .append("Dolazak: ").append(DATE.format(reservation.getCheckInDate())).append('\n')
                .append("Odlazak: ").append(DATE.format(reservation.getCheckOutDate())).append(" (")
                .append(nights(reservation.getCheckInDate(), reservation.getCheckOutDate())).append(" noćenja)\n")
                .append("Gosti: ").append(reservation.getAdultCount()).append(" odraslih");
        if (reservation.getChildCount() > 0) {
            body.append(", ").append(reservation.getChildCount()).append(" djece");
        }
        body.append('\n').append("Tarifa: ").append(price.ratePlanName()).append('\n');
        if (price.packageName() != null) {
            body.append("Paket: ").append(price.packageName()).append('\n');
        }
        body.append("Ukupno: ").append(money(price.totalDue())).append('\n')
                .append("Uplaćeno: ").append(money(netPaid)).append('\n');
        if (reservation.getDepositDueAt() != null && price.depositRequired().compareTo(netPaid) > 0) {
            body.append("Depozit ").append(money(price.depositRequired())).append(" uplatite do ")
                    .append(DATE_TIME.format(reservation.getDepositDueAt().atZone(HOTEL_ZONE)))
                    .append(". Bez depozita rezervacija ističe.\n");
        }
        if (cancellationTerms != null) {
            body.append('\n').append("Uslovi otkazivanja: ").append(cancellationTerms).append('\n');
        }
        body.append("\nSrdačan pozdrav,\nRecepcija ").append(hotel).append('\n');
        return new Message("Potvrda rezervacije " + reservation.getConfirmationCode() + " – " + hotel, body.toString());
    }

    private String hotelName() {
        return hotelProfileRepository.findAll().stream().map(HotelProfile::getName)
                .filter(name -> name != null && !name.isBlank()).findFirst().orElse("BlueStars");
    }

    private static long nights(LocalDate checkIn, LocalDate checkOut) {
        return ChronoUnit.DAYS.between(checkIn, checkOut);
    }

    private static String money(BigDecimal value) {
        return value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() + " " + CURRENCY;
    }

    public record Message(String subject, String body) {
    }

    public record OptionText(int number, String label, String roomTypeName, LocalDate checkIn, LocalDate checkOut,
                             int adults, int children, ReservationPricingResponse pricing) {
    }
}
