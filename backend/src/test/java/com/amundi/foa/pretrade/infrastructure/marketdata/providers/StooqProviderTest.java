package com.amundi.foa.pretrade.infrastructure.marketdata.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.domain.market.DailyClose;
import com.amundi.foa.pretrade.domain.market.PriceHistory;
import com.amundi.foa.pretrade.domain.market.ProviderException;
import com.amundi.foa.pretrade.domain.market.Quote;
import com.amundi.foa.pretrade.domain.model.AssetType;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Sector;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class StooqProviderTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-02T10:00:00Z"), ZoneOffset.UTC);
    private static final Instrument ASML = new Instrument(InstrumentId.of("ASML.AS"), "ASML Holding", "ASML",
            AssetType.EQUITY, Sector.INFORMATION_TECHNOLOGY, "NL", "EUR", Money.eur("700"), BigDecimal.ONE,
            new BigDecimal("0.3"), Set.of());

    private final List<URI> requested = new ArrayList<>();

    private StooqProvider provider(String body) {
        return new StooqProvider((uri, headers) -> {
            requested.add(uri);
            return body;
        }, CLOCK);
    }

    @Test
    void daily_closes_are_parsed_in_date_order_from_the_csv_file() throws IOException {
        PriceHistory history = provider(sample()).dailyCloses(ASML, 30).orElseThrow();

        assertThat(history.closes()).extracting(DailyClose::date).containsExactly(LocalDate.parse("2026-10-27"),
                LocalDate.parse("2026-10-28"), LocalDate.parse("2026-10-29"), LocalDate.parse("2026-10-30"));
        assertThat(history.last().close()).isEqualByComparingTo("698.1");
        assertThat(history.provenance().provider()).isEqualTo("stooq");
        assertThat(history.provenance().live()).isTrue();
        assertThat(requested.get(0).getHost()).isEqualTo("stooq.com");
        assertThat(requested.get(0).getQuery()).contains("s=asml.nl");
    }

    @Test
    void the_quote_is_the_last_close_dated_at_the_end_of_its_trading_day() throws IOException {
        Quote quote = provider(sample()).quote(ASML).orElseThrow();

        assertThat(quote.price()).isEqualByComparingTo("698.1");
        assertThat(quote.provenance().asOf()).isEqualTo(Instant.parse("2026-10-30T17:30:00Z"));
    }

    @Test
    void a_file_without_data_means_no_coverage() {
        assertThat(provider("No data").dailyCloses(ASML, 30)).isEqualTo(Optional.empty());
        assertThat(provider(null).dailyCloses(ASML, 30)).isEqualTo(Optional.empty());
    }

    @Test
    void rows_with_non_positive_prices_or_future_dates_are_rejected() {
        String hostile = "Date,Open,High,Low,Close,Volume\n2026-10-30,1,1,1,-5,1\n2027-01-01,1,1,1,10,1\n2026-10-29,1,1,1,abc,1\n";

        assertThatThrownBy(() -> provider(hostile).dailyCloses(ASML, 30)).isInstanceOf(ProviderException.class);
    }

    @Test
    void symbols_follow_the_exchange_suffixes_of_stooq() {
        assertThat(StooqProvider.symbolOf("ASML.AS")).isEqualTo("asml.nl");
        assertThat(StooqProvider.symbolOf("SIE.DE")).isEqualTo("sie.de");
        assertThat(StooqProvider.symbolOf("TTE.PA")).isEqualTo("tte.fr");
        assertThat(StooqProvider.symbolOf("SHEL.L")).isEqualTo("shel.uk");
        assertThat(StooqProvider.symbolOf("LKOH.MM")).isNull();
    }

    private static String sample() throws IOException {
        try (InputStream input = StooqProviderTest.class.getResourceAsStream("/market/stooq-asml.csv")) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
