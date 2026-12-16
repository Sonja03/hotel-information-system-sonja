package org.unibl.etf.blueStars.models.responses;

import java.math.BigDecimal;
import java.util.List;

/** One payer's part of a demo receipt. */
public record ReceiptPayerLine(String name, String taxId, List<String> charges, BigDecimal amount, BigDecimal paid) {
}
