package com.amundi.foa.pretrade.application.market;

import com.amundi.foa.pretrade.domain.market.DailyClose;
import com.amundi.foa.pretrade.domain.market.DataKind;
import com.amundi.foa.pretrade.domain.market.Fundamentals;
import com.amundi.foa.pretrade.domain.market.MarketDataProvider;
import com.amundi.foa.pretrade.domain.market.NewsItem;
import com.amundi.foa.pretrade.domain.market.PriceHistory;
import com.amundi.foa.pretrade.domain.market.Provenance;
import com.amundi.foa.pretrade.domain.market.ProviderException;
import com.amundi.foa.pretrade.domain.market.Quote;
import com.amundi.foa.pretrade.domain.model.AssetType;
import com.amundi.foa.pretrade.domain.model.FundHoldings;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Sector;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

final class MarketTestKit {

    static final Instant NOW = Instant.parse("2026-11-02T10:00:00Z");
    static final Instrument ASML = equity("ASML.AS", "ASML Holding", "700");
    static final Instrument TTE = equity("TTE.PA", "TotalEnergies", "60");

    private MarketTestKit() {
    }

    static Instrument equity(String id, String name, String price) {
        return new Instrument(InstrumentId.of(id), name, name, AssetType.EQUITY, Sector.ENERGY, "FR", "EUR", Money.eur(price),
                BigDecimal.ONE, new BigDecimal("0.25"), Set.of());
    }

    static InstrumentCatalog catalog(Instrument... instruments) {
        return new InstrumentCatalog() {
            @Override
            public Optional<Instrument> findById(InstrumentId id) {
                return List.of(instruments).stream().filter(instrument -> instrument.id().equals(id)).findFirst();
            }

            @Override
            public List<Instrument> all() {
                return List.of(instruments);
            }

            @Override
            public Optional<FundHoldings> holdingsOf(InstrumentId fundId) {
                return Optional.empty();
            }
        };
    }

    static final class MutableClock extends Clock {
        private Instant now = NOW;

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    /** A provider whose answer is scripted per call; counts the calls it receives. */
    static final class FakeProvider implements MarketDataProvider {
        final String name;
        final boolean live;
        boolean configured = true;
        Supplier<Optional<Quote>> quotes;
        Instant asOf = NOW;
        BigDecimal price = new BigDecimal("701.5");
        int calls;

        FakeProvider(String name, boolean live) {
            this.name = name;
            this.live = live;
            this.quotes = () -> Optional.of(new Quote(ASML.id(), price, "EUR", new Provenance(name, live, asOf)));
        }

        FakeProvider failing(ProviderException.Reason reason) {
            quotes = () -> {
                throw new ProviderException(reason, name + " failed");
            };
            return this;
        }

        FakeProvider empty() {
            quotes = Optional::empty;
            return this;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public boolean live() {
            return live;
        }

        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public Set<DataKind> kinds() {
            return EnumSet.allOf(DataKind.class);
        }

        @Override
        public Optional<Quote> quote(Instrument instrument) {
            calls++;
            return quotes.get().map(quote -> new Quote(instrument.id(), quote.price(), quote.currency(), quote.provenance()));
        }

        @Override
        public Optional<PriceHistory> dailyCloses(Instrument instrument, int days) {
            calls++;
            return Optional.of(new PriceHistory(instrument.id(), List.of(
                    new DailyClose(LocalDate.parse("2026-10-29"), new BigDecimal("690")),
                    new DailyClose(LocalDate.parse("2026-10-30"), new BigDecimal("700"))),
                    new Provenance(name, live, asOf)));
        }

        @Override
        public List<NewsItem> news(Instrument instrument, int days) {
            calls++;
            return List.of(new NewsItem(name + "-1", "Chip export rules tightened", "", "", "Reuters", asOf, -2.0,
                    new Provenance(name, live, asOf)));
        }

        @Override
        public Optional<Fundamentals> fundamentals(Instrument instrument) {
            calls++;
            return Optional.of(new Fundamentals(instrument.id(), Map.of(), new Provenance(name, live, asOf)));
        }
    }
}
