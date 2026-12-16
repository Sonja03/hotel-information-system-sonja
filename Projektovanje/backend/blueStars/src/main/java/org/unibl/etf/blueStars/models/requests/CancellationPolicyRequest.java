package org.unibl.etf.blueStars.models.requests;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record CancellationPolicyRequest(
        @NotBlank @Size(max = 80) String name,
        @Size(max = 300) String description,
        @NotNull @PositiveOrZero @Max(365) Integer freeCancellationDays,
        @NotNull @DecimalMin("0.00") @DecimalMax("100.00") @Digits(integer = 3, fraction = 2) BigDecimal lateCancellationPercent,
        @NotNull @DecimalMin("0.00") @DecimalMax("100.00") @Digits(integer = 3, fraction = 2) BigDecimal noShowPercent,
        boolean nonRefundable,
        boolean defaultPolicy,
        boolean active
) {
}
