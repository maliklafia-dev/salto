package com.amundi.foa.pretrade.domain.market;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public sealed interface MarketEvent {

    String portfolioId();

    record QuoteBoard(String portfolioId, Instant refreshedAt, List<QuoteLine> lines) implements MarketEvent {
        public QuoteBoard {
            lines = List.copyOf(lines);
        }
    }

    record QuoteLine(String instrumentId, String name, BigDecimal price, String currency, String provider,
                     Freshness freshness, Instant asOf, BigDecimal changePct) {
    }
}
