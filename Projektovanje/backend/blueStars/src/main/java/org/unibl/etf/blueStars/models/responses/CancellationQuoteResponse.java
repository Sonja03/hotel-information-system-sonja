package org.unibl.etf.blueStars.models.responses;

import org.unibl.etf.blueStars.models.enums.ReservationStatus;

import java.math.BigDecimal;

/**
 * Settlement of a cancellation or no-show: what the hotel keeps, what it returns and what is still owed.
 *
 * @param settled true when the reservation is already closed and the penalty is fixed
 */
public record CancellationQuoteResponse(
        Integer reservationId,
        ReservationStatus closingStatus,
        boolean settled,
        String policyName,
        String terms,
        long daysBeforeArrival,
        boolean freeOfCharge,
        BigDecimal penaltyPercent,
        BigDecimal reservationTotal,
        BigDecimal penaltyAmount,
        BigDecimal netPaid,
        BigDecimal retainedAmount,
        BigDecimal refundDue,
        BigDecimal debt
) {
}
