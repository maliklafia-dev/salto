package com.amundi.foa.pretrade.infrastructure.marketdata.providers;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.domain.market.DailyClose;
import com.amundi.foa.pretrade.domain.model.AssetType;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Sector;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Set;
import org.junit.jupiter.api.Test;

class YahooExchangeDateTest {

    @Test
    void daily_bars_are_dated_in_the_exchange_time_zone() throws IOException {
        String body;
        try (InputStream input = getClass().getResourceAsStream("/market/yahoo-bhp.json")) {
            body = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        Instrument bhp = new Instrument(InstrumentId.of("BHP.AX"), "BHP Group", "BHP", AssetType.EQUITY, Sector.MATERIALS, "AU",
                "AUD", Money.eur("27"), BigDecimal.ONE, new BigDecimal("0.25"), Set.of());
        YahooChartProvider yahoo = new YahooChartProvider((uri, headers) -> body,
                Clock.fixed(Instant.parse("2026-11-02T10:00:00Z"), ZoneOffset.UTC));

        assertThat(yahoo.dailyCloses(bhp, 5).orElseThrow().closes()).extracting(DailyClose::date)
                .containsExactly(LocalDate.parse("2026-10-29"), LocalDate.parse("2026-10-30"));
    }
}
