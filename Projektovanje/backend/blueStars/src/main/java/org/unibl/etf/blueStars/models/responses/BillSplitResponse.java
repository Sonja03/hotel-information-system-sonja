package org.unibl.etf.blueStars.models.responses;

import org.unibl.etf.blueStars.models.enums.ChargeCategory;
import org.unibl.etf.blueStars.models.enums.PayerType;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Who owes what on one reservation.
 *
 * @param charges  bill amount per category after discounts (or the penalty share for a closed reservation)
 * @param settled  true when every payer's balance is zero
 */
public record BillSplitResponse(
        Integer reservationId,
        BigDecimal total,
        BigDecimal netPaid,
        BigDecimal balance,
        boolean settled,
        Map<ChargeCategory, BigDecimal> charges,
        List<PayerBalance> payers
) {
    /**
     * @param payerId null for the implicit single payer of a reservation without payer records
     * @param balance positive when the payer still owes money, negative when the payer paid too much
     */
    public record PayerBalance(Integer payerId, String name, PayerType payerType, boolean primary,
                               List<ChargeCategory> categories, BigDecimal due, BigDecimal paid, BigDecimal balance) {
    }
}
