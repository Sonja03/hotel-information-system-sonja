package org.unibl.etf.blueStars.models.responses;

import org.unibl.etf.blueStars.models.enums.ReservationStatus;
import org.unibl.etf.blueStars.models.entities.BookingContact;
import org.unibl.etf.blueStars.models.entities.Reservation;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record ReservationDetailsResponse(
        Integer reservationId,
        Integer apartmentId,
        String apartmentName,
        LocalDate checkInDate,
        LocalDate checkOutDate,
        long nights,
        Integer guestCount,
        Integer adultCount,
        Integer childCount,
        String confirmationCode,
        BigDecimal nightlyRate,
        BigDecimal totalPrice,
        String note,
        ReservationStatus status,
        Integer createdByUserId,
        Integer checkInClaimedByUserId,
        Instant checkInClaimedAt,
        Integer checkedInByUserId,
        Instant checkedInAt,
        Integer checkedOutByUserId,
        Instant checkedOutAt,
        Long version,
        Instant createdAt,
        Instant updatedAt,
        BookingContact contact,
        Instant depositDueAt,
        Integer reservationGroupId,
        String reservationGroupCode
) {
    /** Single mapping used by every service that returns reservation details. */
    public static ReservationDetailsResponse from(Reservation reservation, BigDecimal totalDue) {
        long nights = java.time.temporal.ChronoUnit.DAYS.between(
                reservation.getCheckInDate(), reservation.getCheckOutDate());
        return new ReservationDetailsResponse(
                reservation.getReservationId(), reservation.getApartment().getApartmentId(),
                reservation.getApartment().getName(), reservation.getCheckInDate(), reservation.getCheckOutDate(),
                nights, reservation.getGuestQuantity(), reservation.getAdultCount(), reservation.getChildCount(),
                reservation.getConfirmationCode(), reservation.getNightlyRate(), totalDue, reservation.getNote(),
                reservation.getStatus(), reservation.getCreatedBy().getUserId(),
                reservation.getCheckInClaimedBy() == null ? null : reservation.getCheckInClaimedBy().getUserId(),
                reservation.getCheckInClaimedAt(),
                reservation.getCheckedInBy() == null ? null : reservation.getCheckedInBy().getUserId(),
                reservation.getCheckedInAt(),
                reservation.getCheckedOutBy() == null ? null : reservation.getCheckedOutBy().getUserId(),
                reservation.getCheckedOutAt(), reservation.getVersion(),
                reservation.getCreatedAt(), reservation.getUpdatedAt(), reservation.getContact(),
                reservation.getDepositDueAt(),
                reservation.getGroup() == null ? null : reservation.getGroup().getReservationGroupId(),
                reservation.getGroup() == null ? null : reservation.getGroup().getGroupCode());
    }
}
