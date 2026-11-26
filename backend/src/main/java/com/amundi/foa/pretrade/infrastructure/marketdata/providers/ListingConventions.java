package com.amundi.foa.pretrade.infrastructure.marketdata.providers;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Set;

/**
 * Listing conventions shared by the providers: US listings are identified with a venue suffix (AAPL.O, JPM.N) that
 * providers do not use, and London listings are quoted in pence while the catalog prices them in pounds.
 */
final class ListingConventions {

    private static final Set<String> US_VENUES = Set.of("O", "OQ", "N", "K", "A", "P");
    private static final BigDecimal PENCE_PER_POUND = BigDecimal.valueOf(100);

    private ListingConventions() {
    }

    static boolean isUsListing(String instrumentId) {
        return US_VENUES.contains(suffix(instrumentId));
    }

    static String providerSymbol(String instrumentId) {
        return isUsListing(instrumentId) ? base(instrumentId) : instrumentId;
    }

    static boolean isLondonListing(String instrumentId) {
        return "L".equals(suffix(instrumentId));
    }

    static BigDecimal penceToPounds(BigDecimal pence) {
        return pence.divide(PENCE_PER_POUND, MathContext.DECIMAL64);
    }

    static String base(String instrumentId) {
        int dot = instrumentId.lastIndexOf('.');
        return dot < 1 ? instrumentId : instrumentId.substring(0, dot);
    }

    private static String suffix(String instrumentId) {
        int dot = instrumentId.lastIndexOf('.');
        return dot < 1 ? "" : instrumentId.substring(dot + 1);
    }
}
