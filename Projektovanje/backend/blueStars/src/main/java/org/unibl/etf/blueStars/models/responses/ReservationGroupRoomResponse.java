package org.unibl.etf.blueStars.models.responses;

import org.unibl.etf.blueStars.models.enums.ReservationStatus;

import java.math.BigDecimal;

public record ReservationGroupRoomResponse(
        Integer groupRoomId,
        Integer apartmentId,
        String apartmentName,
        String apartmentTypeName,
        Integer capacity,
        Integer adultCount,
        Integer childCount,
        Integer ratePlanId,
        String ratePlanName,
        Integer stayPackageId,
        String stayPackageName,
        Integer reservationId,
        String confirmationCode,
        ReservationStatus reservationStatus,
        BigDecimal totalDue,
        boolean available
) {
}
