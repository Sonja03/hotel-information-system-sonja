package org.unibl.etf.blueStars.models.responses;

import org.unibl.etf.blueStars.models.enums.BookingSource;
import org.unibl.etf.blueStars.models.enums.ReservationGroupStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record ReservationGroupResponse(
        Integer groupId,
        String groupCode,
        String name,
        String contactName,
        String contactPhone,
        String contactEmail,
        BookingSource bookingSource,
        LocalDate checkInDate,
        LocalDate checkOutDate,
        long nights,
        ReservationGroupStatus status,
        Instant blockExpiresAt,
        String note,
        String reviewReason,
        int roomCount,
        int guestCount,
        BigDecimal totalDue,
        List<ReservationGroupRoomResponse> rooms,
        Long version,
        Instant createdAt
) {
}
