package org.unibl.etf.blueStars.models.responses;

import org.unibl.etf.blueStars.models.entities.ReservationPayer;
import org.unibl.etf.blueStars.models.enums.PayerType;

public record ReservationPayerResponse(
        Integer payerId, String name, PayerType payerType, String taxId, String email, String address, boolean primary
) {
    public static ReservationPayerResponse from(ReservationPayer payer) {
        return new ReservationPayerResponse(payer.getReservationPayerId(), payer.getName(), payer.getPayerType(),
                payer.getTaxId(), payer.getEmail(), payer.getAddress(), payer.isPrimary());
    }
}
