package org.unibl.etf.blueStars.services;

import org.springframework.stereotype.Component;
import org.unibl.etf.blueStars.models.entities.Reservation;

import java.math.BigDecimal;

/** Human-readable cancellation terms stored on a reservation, used in guest messages and settlements. */
@Component
public class CancellationTermsFormatter {
    public String describe(Reservation reservation) {
        if (reservation.getCancellationPolicyName() == null) {
            return null;
        }
        String late = percent(reservation.getLateCancellationPercent());
        String noShow = percent(reservation.getNoShowPercent());
        if (Boolean.TRUE.equals(reservation.getNonRefundable())) {
            return reservation.getCancellationPolicyName() + ": pri otkazivanju hotel zadržava " + late
                    + " iznosa rezervacije, a pri nedolasku " + noShow + ".";
        }
        return reservation.getCancellationPolicyName() + ": besplatno otkazivanje najkasnije "
                + reservation.getFreeCancellationDays() + " dana prije dolaska; kasnije otkazivanje "
                + late + " iznosa rezervacije; nedolazak " + noShow + ".";
    }

    private static String percent(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString() + " %";
    }
}
