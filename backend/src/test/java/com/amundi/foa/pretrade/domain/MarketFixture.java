package com.amundi.foa.pretrade.domain;

import com.amundi.foa.pretrade.domain.model.AssetType;
import com.amundi.foa.pretrade.domain.model.Benchmark;
import com.amundi.foa.pretrade.domain.model.BenchmarkId;
import com.amundi.foa.pretrade.domain.model.ControversialActivity;
import com.amundi.foa.pretrade.domain.model.FundHoldings;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.PortfolioId;
import com.amundi.foa.pretrade.domain.model.Position;
import com.amundi.foa.pretrade.domain.model.Sector;
import com.amundi.foa.pretrade.domain.model.Weight;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Small market used by domain tests. Reference portfolio (100 M EUR): cash 10, ALPHA 30, CHARLIE 30,
 * FUND_MIX 20 (ALPHA 50%, BRAVO 30%, CHARLIE 20%), DELTA 10. Benchmark: ALPHA 40, BRAVO 20, CHARLIE 30, DELTA 10.
 */
public final class MarketFixture {

    public static final InstrumentId ALPHA = InstrumentId.of("ALPHA");
    public static final InstrumentId BRAVO = InstrumentId.of("BRAVO");
    public static final InstrumentId CHARLIE = InstrumentId.of("CHARLIE");
    public static final InstrumentId DELTA = InstrumentId.of("DELTA");
    public static final InstrumentId COALCO = InstrumentId.of("COALCO");
    public static final InstrumentId RUSCO = InstrumentId.of("RUSCO");
    public static final InstrumentId FUND_MIX = InstrumentId.of("FUND_MIX");
    public static final InstrumentId FUND_MAT = InstrumentId.of("FUND_MAT");
    public static final InstrumentId FUND_OF_FUNDS = InstrumentId.of("FUND_OF_FUNDS");
    public static final InstrumentId LOOP = InstrumentId.of("LOOP");
    public static final PortfolioId PORTFOLIO_ID = PortfolioId.of("TEST-PF");
    public static final BenchmarkId BENCHMARK_ID = BenchmarkId.of("TEST-BM");

    private MarketFixture() {
    }

    public static InstrumentCatalog catalog() {
        Map<InstrumentId, Instrument> instruments = new LinkedHashMap<>();
        for (Instrument instrument : List.of(
                equity(ALPHA, "Alpha", Sector.INFORMATION_TECHNOLOGY, "FR", "EUR", "100", "10", "0.30"),
                equity(BRAVO, "Bravo", Sector.ENERGY, "FR", "EUR", "50", "200", "0.25"),
                equity(CHARLIE, "Charlie", Sector.FINANCIALS, "DE", "EUR", "20", "5", "0.20"),
                equity(DELTA, "Delta", Sector.UTILITIES, "GB", "GBP", "10", "300", "0.18"),
                equity(COALCO, "Coalco", Sector.MATERIALS, "GB", "GBP", "4", "800", "0.35", ControversialActivity.THERMAL_COAL),
                equity(RUSCO, "Rusco", Sector.ENERGY, "RU", "RUB", "2", "400", "0.40"),
                fund(FUND_MIX, "Mixed Fund"),
                fund(FUND_MAT, "Materials Fund"),
                fund(FUND_OF_FUNDS, "Fund of Funds"),
                fund(LOOP, "Looping Fund"))) {
            instruments.put(instrument.id(), instrument);
        }
        Map<InstrumentId, FundHoldings> holdings = Map.of(
                FUND_MIX, holdings(FUND_MIX, ALPHA, "50", BRAVO, "30", CHARLIE, "20"),
                FUND_MAT, holdings(FUND_MAT, COALCO, "40", DELTA, "60"),
                FUND_OF_FUNDS, holdings(FUND_OF_FUNDS, FUND_MIX, "50", CHARLIE, "50"),
                LOOP, holdings(LOOP, LOOP, "100"));
        return new InstrumentCatalog() {
            @Override
            public Optional<Instrument> findById(InstrumentId id) {
                return Optional.ofNullable(instruments.get(id));
            }

            @Override
            public List<Instrument> all() {
                return List.copyOf(instruments.values());
            }

            @Override
            public Optional<FundHoldings> holdingsOf(InstrumentId fundId) {
                return Optional.ofNullable(holdings.get(fundId));
            }
        };
    }

    public static Portfolio referencePortfolio() {
        return portfolio("10", ALPHA, "30", CHARLIE, "30", FUND_MIX, "20", DELTA, "10");
    }

    public static Portfolio portfolio(String cashMillions, Object... idAndMillions) {
        var positions = new java.util.ArrayList<Position>();
        for (int i = 0; i < idAndMillions.length; i += 2) {
            positions.add(new Position((InstrumentId) idAndMillions[i], Money.millions((String) idAndMillions[i + 1])));
        }
        return new Portfolio(PORTFOLIO_ID, "Test portfolio", BENCHMARK_ID, Money.millions(cashMillions), positions);
    }

    public static Benchmark benchmark() {
        Map<InstrumentId, Weight> weights = new LinkedHashMap<>();
        weights.put(ALPHA, Weight.ofPercent("40"));
        weights.put(BRAVO, Weight.ofPercent("20"));
        weights.put(CHARLIE, Weight.ofPercent("30"));
        weights.put(DELTA, Weight.ofPercent("10"));
        return new Benchmark(BENCHMARK_ID, "Test benchmark", weights);
    }

    private static Instrument equity(InstrumentId id, String issuer, Sector sector, String country, String currency,
                                     String price, String carbon, String volatility, ControversialActivity... activities) {
        return new Instrument(id, issuer + " SA", issuer, AssetType.EQUITY, sector, country, currency, Money.eur(price),
                new BigDecimal(carbon), new BigDecimal(volatility), Set.copyOf(Arrays.asList(activities)));
    }

    private static Instrument fund(InstrumentId id, String name) {
        return new Instrument(id, name, name, AssetType.FUND, Sector.DIVERSIFIED, "IE", "EUR", Money.eur("100"),
                BigDecimal.ZERO, new BigDecimal("0.20"), Set.of());
    }

    private static FundHoldings holdings(InstrumentId fund, Object... idAndPercent) {
        Map<InstrumentId, Weight> constituents = new LinkedHashMap<>();
        for (int i = 0; i < idAndPercent.length; i += 2) {
            constituents.put((InstrumentId) idAndPercent[i], Weight.ofPercent((String) idAndPercent[i + 1]));
        }
        return new FundHoldings(fund, constituents);
    }
}
