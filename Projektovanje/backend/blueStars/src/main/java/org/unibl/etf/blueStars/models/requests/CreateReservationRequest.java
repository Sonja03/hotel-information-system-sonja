package org.unibl.etf.blueStars.models.requests;

import jakarta.validation.constraints.*;
import jakarta.validation.Valid;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.util.List;

public record CreateReservationRequest(
        @NotNull Integer apartmentId,
        @NotNull @FutureOrPresent LocalDate checkInDate,
        @NotNull @Future LocalDate checkOutDate,
        @NotNull @Positive Integer adultCount,
        @NotNull @PositiveOrZero Integer childCount,
        @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal nightlyRate,
        @NotNull Integer ratePlanId,
        Integer stayPackageId,
        @Size(max = 40) String promotionCode,
        @Size(max = 40) String voucherCode,
        List<@Valid ExtraServiceSelectionRequest> extraServices,
        @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal depositRequired,
        @Size(max = 256) String note,
        @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal expectedTotal,
        @Valid BookingContactRequest contact,
        Instant depositDueAt,
        @Positive Integer waitlistId
) {
    public CreateReservationRequest(Integer apartmentId, LocalDate checkInDate, LocalDate checkOutDate,
                                    Integer adultCount, Integer childCount, BigDecimal nightlyRate, Integer ratePlanId,
                                    Integer stayPackageId, String promotionCode, String voucherCode,
                                    List<ExtraServiceSelectionRequest> extraServices, BigDecimal depositRequired,
                                    String note) {
        this(apartmentId, checkInDate, checkOutDate, adultCount, childCount, nightlyRate, ratePlanId,
                stayPackageId, promotionCode, voucherCode, extraServices, depositRequired, note, null, null, null, null);
    }

    public CreateReservationRequest(
            Integer apartmentId,
            LocalDate checkInDate,
            LocalDate checkOutDate,
            Integer guestCount,
            BigDecimal nightlyRate,
            String note
    ) {
        this(apartmentId, checkInDate, checkOutDate, guestCount, 0, nightlyRate, 1,
                null, null, null, List.of(), BigDecimal.ZERO, note);
    }
}
