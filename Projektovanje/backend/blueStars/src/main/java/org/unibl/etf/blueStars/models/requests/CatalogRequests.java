package org.unibl.etf.blueStars.models.requests;

import jakarta.validation.constraints.*;
import org.unibl.etf.blueStars.models.enums.BoardType;
import org.unibl.etf.blueStars.models.enums.DiscountType;
import org.unibl.etf.blueStars.models.enums.PricingUnit;

import java.math.BigDecimal;

/**
 * Manager requests for the booking catalogue. Changes apply to new bookings only:
 * a reservation keeps the names and prices copied onto it when it was made.
 */
public final class CatalogRequests {
    private CatalogRequests() {
    }

    public record RatePlan(
            @NotBlank @Size(max = 80) String name,
            @NotNull BoardType boardType,
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal boardSupplementPerNight,
            Integer cancellationPolicyId,
            boolean active
    ) {
    }

    public record StayPackage(
            @NotBlank @Size(max = 80) String name,
            @Size(max = 300) String description,
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal price,
            boolean active
    ) {
    }

    public record ExtraService(
            @NotBlank @Size(max = 80) String name,
            @Size(max = 300) String description,
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal price,
            @NotNull PricingUnit pricingUnit,
            boolean active
    ) {
    }

    public record Promotion(
            @NotBlank @Size(max = 40) @Pattern(regexp = "[A-Za-z0-9_-]+") String code,
            @NotNull DiscountType discountType,
            @NotNull @DecimalMin(value = "0.00", inclusive = false) @Digits(integer = 10, fraction = 2) BigDecimal value,
            boolean active
    ) {
        @AssertTrue(message = "A percentage discount cannot exceed 100.")
        public boolean isPercentWithinRange() {
            return discountType != DiscountType.PERCENT || value == null || value.compareTo(BigDecimal.valueOf(100)) <= 0;
        }
    }

    public record Voucher(
            @NotBlank @Size(max = 40) @Pattern(regexp = "[A-Za-z0-9_-]+") String code,
            @NotNull @DecimalMin(value = "0.00", inclusive = false) @Digits(integer = 10, fraction = 2) BigDecimal amount,
            boolean active
    ) {
    }
}
