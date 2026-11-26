package com.amundi.foa.pretrade.application.port.in;

import java.math.BigDecimal;

/**
 * Order as expressed by a caller: side and instrument as free text, amount in EUR, optional limit price in EUR.
 */
public record OrderRequest(String side, String instrument, BigDecimal amountEur, BigDecimal limitPrice) {
}
