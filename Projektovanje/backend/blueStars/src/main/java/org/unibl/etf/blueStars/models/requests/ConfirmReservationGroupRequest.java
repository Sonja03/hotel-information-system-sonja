package org.unibl.etf.blueStars.models.requests;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Confirms all rooms of a group at once.
 *
 * @param depositPerRoom deposit required on every room reservation; zero or null confirms them immediately
 * @param expectedTotal  group total shown to the guest; the confirmation stops if the price changed
 */
public record ConfirmReservationGroupRequest(
        @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal depositPerRoom,
        Instant depositDueAt,
        @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal expectedTotal,
        Long expectedVersion
) {
}
