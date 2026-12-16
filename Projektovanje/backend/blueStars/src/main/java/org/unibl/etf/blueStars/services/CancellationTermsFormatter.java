package org.unibl.etf.blueStars.services;

import org.springframework.stereotype.Component;
import org.unibl.etf.blueStars.models.entities.Reservation;

/** Human-readable cancellation terms for guest messages. */
@Component
public class CancellationTermsFormatter {
    public String describe(Reservation reservation) {
        return null;
    }
}
