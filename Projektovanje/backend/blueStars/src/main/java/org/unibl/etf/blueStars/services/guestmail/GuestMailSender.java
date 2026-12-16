package org.unibl.etf.blueStars.services.guestmail;

import org.unibl.etf.blueStars.models.enums.GuestEmailChannel;
import org.unibl.etf.blueStars.models.enums.GuestEmailStatus;

/** Delivers a plain-text e-mail to a guest and reports what happened; never throws. */
public interface GuestMailSender {
    Delivery send(String recipient, String subject, String body);

    record Delivery(GuestEmailChannel channel, GuestEmailStatus status, String error) {
    }
}
