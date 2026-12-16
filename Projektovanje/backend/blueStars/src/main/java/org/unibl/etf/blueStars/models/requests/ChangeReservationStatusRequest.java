package org.unibl.etf.blueStars.models.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.unibl.etf.blueStars.models.enums.ReservationStatus;

public record ChangeReservationStatusRequest(
        @NotNull ReservationStatus status,
        @NotBlank @Size(max = 300) String reason,
        @jakarta.validation.constraints.DecimalMin("0.00") java.math.BigDecimal expectedPenalty
) {
    public ChangeReservationStatusRequest(ReservationStatus status, String reason) {
        this(status, reason, null);
    }
}
