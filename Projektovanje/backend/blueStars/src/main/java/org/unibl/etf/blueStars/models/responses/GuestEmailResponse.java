package org.unibl.etf.blueStars.models.responses;

import org.unibl.etf.blueStars.models.entities.GuestEmail;
import org.unibl.etf.blueStars.models.enums.GuestEmailChannel;
import org.unibl.etf.blueStars.models.enums.GuestEmailKind;
import org.unibl.etf.blueStars.models.enums.GuestEmailStatus;

import java.time.Instant;

public record GuestEmailResponse(
        Long emailId,
        GuestEmailKind kind,
        Integer offerId,
        Integer reservationId,
        String recipient,
        String subject,
        String body,
        GuestEmailChannel channel,
        GuestEmailStatus status,
        String errorMessage,
        Integer sentByUserId,
        Instant createdAt
) {
    public static GuestEmailResponse from(GuestEmail email) {
        return new GuestEmailResponse(email.getGuestEmailId(), email.getKind(),
                email.getOffer() == null ? null : email.getOffer().getReservationOfferId(),
                email.getReservation() == null ? null : email.getReservation().getReservationId(),
                email.getRecipient(), email.getSubject(), email.getBody(), email.getChannel(), email.getStatus(),
                email.getErrorMessage(), email.getSentBy().getUserId(), email.getCreatedAt());
    }
}
