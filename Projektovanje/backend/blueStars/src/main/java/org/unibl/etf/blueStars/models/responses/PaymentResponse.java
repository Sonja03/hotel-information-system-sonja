package org.unibl.etf.blueStars.models.responses;

import org.unibl.etf.blueStars.models.enums.PaymentType;
import org.unibl.etf.blueStars.models.enums.PaymentMethod;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(
        Long paymentId,
        Integer reservationId,
        PaymentType type,
        BigDecimal amount,
        Long referencedPaymentId,
        String reference,
        String reason,
        Integer recordedByUserId,
        Instant recordedAt,
        PaymentMethod method,
        Integer payerId,
        String payerName
) {
}
