package org.unibl.etf.blueStars.services;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.exceptions.DomainConflictException;
import org.unibl.etf.blueStars.models.entities.AppUser;
import org.unibl.etf.blueStars.models.entities.GuestEmail;
import org.unibl.etf.blueStars.models.entities.Reservation;
import org.unibl.etf.blueStars.models.enums.AuditEvent;
import org.unibl.etf.blueStars.models.enums.GuestEmailKind;
import org.unibl.etf.blueStars.models.enums.ReservationStatus;
import org.unibl.etf.blueStars.models.responses.GuestEmailResponse;
import org.unibl.etf.blueStars.repositories.AppUserRepository;
import org.unibl.etf.blueStars.repositories.PaymentRepository;
import org.unibl.etf.blueStars.repositories.ReservationRepository;
import org.unibl.etf.blueStars.services.guestmail.GuestEmailService;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

/** Sends the reservation confirmation to the booking contact and keeps the delivery result. */
@Service
@RequiredArgsConstructor
public class ReservationEmailService {
    private static final EnumSet<ReservationStatus> CONFIRMABLE = EnumSet.of(
            ReservationStatus.PENDING_DEPOSIT, ReservationStatus.CONFIRMED, ReservationStatus.CHECKED_IN);

    private final ReservationRepository reservationRepository;
    private final PaymentRepository paymentRepository;
    private final AppUserRepository appUserRepository;
    private final ReservationPricingService pricingService;
    private final GuestEmailService guestEmailService;
    private final CancellationTermsFormatter cancellationTermsFormatter;
    private final AuditLogService auditLogService;

    @Transactional
    public GuestEmailResponse sendConfirmation(Integer reservationId, String actorEmail) {
        Reservation reservation = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new EntityNotFoundException("Reservation not found."));
        if (!CONFIRMABLE.contains(reservation.getStatus())) {
            throw new DomainConflictException("A confirmation can be sent only for an active reservation.");
        }
        String recipient = reservation.getContact() == null ? null : reservation.getContact().getEmail();
        if (recipient == null) {
            throw new DomainConflictException("Add the booking contact's e-mail address before sending a confirmation.");
        }
        AppUser actor = appUserRepository.findByEmailIgnoreCase(actorEmail)
                .orElseThrow(() -> new EntityNotFoundException("Authenticated user not found."));
        GuestEmail email = guestEmailService.deliver(GuestEmailKind.RESERVATION_CONFIRMATION, null, reservation,
                recipient, guestEmailService.confirmationMessage(reservation, pricingService.pricing(reservation),
                        paymentRepository.netPaid(reservationId), cancellationTermsFormatter.describe(reservation)),
                actor);
        auditLogService.record(AuditEvent.RESERVATION_CONFIRMATION_SENT, actor, reservation, reservation.getApartment(),
                null, "Confirmation e-mail " + email.getStatus().name().toLowerCase(Locale.ROOT) + ".");
        return GuestEmailResponse.from(email);
    }

    @Transactional(readOnly = true)
    public List<GuestEmailResponse> emails(Integer reservationId) {
        if (!reservationRepository.existsById(reservationId)) {
            throw new EntityNotFoundException("Reservation not found.");
        }
        return guestEmailService.forReservation(reservationId);
    }
}
