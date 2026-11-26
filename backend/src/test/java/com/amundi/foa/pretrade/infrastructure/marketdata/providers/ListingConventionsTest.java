package com.amundi.foa.pretrade.infrastructure.marketdata.providers;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.domain.model.AssetType;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Sector;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ListingConventionsTest {

    private static final Clock DURING_SESSION = Clock.fixed(Instant.parse("2026-10-30T11:00:00Z"), ZoneOffset.UTC);

    @Test
    void us_listings_drop_their_venue_suffix_and_map_to_stooq_us() {
        assertThat(ListingConventions.providerSymbol("AAPL.O")).isEqualTo("AAPL");
        assertThat(ListingConventions.providerSymbol("JPM.N")).isEqualTo("JPM");
        assertThat(ListingConventions.providerSymbol("ASML.AS")).isEqualTo("ASML.AS");
        assertThat(StooqProvider.symbolOf("AAPL.O")).isEqualTo("aapl.us");
    }

    @Test
    void london_closes_in_pence_become_pounds() {
        Instrument shell = new Instrument(InstrumentId.of("SHEL.L"), "Shell", "Shell", AssetType.EQUITY, Sector.ENERGY, "GB",
                "GBP", Money.eur("27"), BigDecimal.ONE, new BigDecimal("0.25"), Set.of());
        StooqProvider stooq = new StooqProvider((uri, headers) -> "Date,Open,High,Low,Close,Volume\n2026-10-29,1,1,1,2712.5,1\n",
                DURING_SESSION);

        assertThat(stooq.dailyCloses(shell, 5).orElseThrow().last().close()).isEqualByComparingTo("27.125");
    }

    @Test
    void a_row_of_the_current_session_is_dated_now_not_in_the_future() {
        Instrument asml = new Instrument(InstrumentId.of("ASML.AS"), "ASML", "ASML", AssetType.EQUITY, Sector.INFORMATION_TECHNOLOGY,
                "NL", "EUR", Money.eur("700"), BigDecimal.ONE, new BigDecimal("0.3"), Set.of());
        List<URI> calls = new ArrayList<>();
        StooqProvider stooq = new StooqProvider((uri, headers) -> {
            calls.add(uri);
            return "Date,Open,High,Low,Close,Volume\n2026-10-30,1,1,1,700,1\n";
        }, DURING_SESSION);

        assertThat(stooq.dailyCloses(asml, 5).orElseThrow().provenance().asOf()).isEqualTo(DURING_SESSION.instant());
    }
}
