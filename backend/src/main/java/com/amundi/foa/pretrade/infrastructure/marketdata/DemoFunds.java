package com.amundi.foa.pretrade.infrastructure.marketdata;

import static com.amundi.foa.pretrade.domain.compliance.InstrumentSpecifications.domiciledIn;
import static com.amundi.foa.pretrade.domain.compliance.InstrumentSpecifications.involvedIn;

import com.amundi.foa.pretrade.domain.compliance.CarbonIntensityRule;
import com.amundi.foa.pretrade.domain.compliance.ExclusionRule;
import com.amundi.foa.pretrade.domain.compliance.IssuerConcentrationRule;
import com.amundi.foa.pretrade.domain.compliance.LargeExposuresRule;
import com.amundi.foa.pretrade.domain.compliance.Mandate;
import com.amundi.foa.pretrade.domain.compliance.SectorDeviationRule;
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
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The two funds added to the ISR demo fund: a European core fund under a UCITS-style mandate and a world climate
 * fund measured against an illustrative world benchmark. All figures are fictitious.
 */
final class DemoFunds {

    static final PortfolioId CORE_ID = PortfolioId.of("AMUNDI-EUR-CORE");
    static final PortfolioId WORLD_ID = PortfolioId.of("AMUNDI-WLD-CLIMATE");
    static final BenchmarkId WORLD_BENCHMARK_ID = BenchmarkId.of("MSCIW");
    static final String WORLD_ETF = "WLD.PA";

    private static final Object[][] WORLD_EQUITIES = {
            {"AAPL.O", "Apple", Sector.INFORMATION_TECHNOLOGY, "US", "USD", "190", "14", "0.28"},
            {"MSFT.O", "Microsoft", Sector.INFORMATION_TECHNOLOGY, "US", "USD", "410", "11", "0.25"},
            {"NVDA.O", "NVIDIA", Sector.INFORMATION_TECHNOLOGY, "US", "USD", "120", "9", "0.45"},
            {"AMZN.O", "Amazon", Sector.CONSUMER_DISCRETIONARY, "US", "USD", "185", "48", "0.30"},
            {"GOOGL.O", "Alphabet", Sector.COMMUNICATION_SERVICES, "US", "USD", "165", "17", "0.28"},
            {"META.O", "Meta Platforms", Sector.COMMUNICATION_SERVICES, "US", "USD", "500", "9", "0.34"},
            {"TSLA.O", "Tesla", Sector.CONSUMER_DISCRETIONARY, "US", "USD", "250", "32", "0.55"},
            {"JPM.N", "JPMorgan Chase", Sector.FINANCIALS, "US", "USD", "200", "7", "0.24"},
            {"V.N", "Visa", Sector.FINANCIALS, "US", "USD", "270", "4", "0.21"},
            {"MA.N", "Mastercard", Sector.FINANCIALS, "US", "USD", "450", "5", "0.22"},
            {"UNH.N", "UnitedHealth", Sector.HEALTH_CARE, "US", "USD", "520", "9", "0.22"},
            {"JNJ.N", "Johnson & Johnson", Sector.HEALTH_CARE, "US", "USD", "150", "24", "0.17"},
            {"LLY.N", "Eli Lilly", Sector.HEALTH_CARE, "US", "USD", "800", "18", "0.30"},
            {"PG.N", "Procter & Gamble", Sector.CONSUMER_STAPLES, "US", "USD", "165", "58", "0.16"},
            {"KO.N", "Coca-Cola", Sector.CONSUMER_STAPLES, "US", "USD", "62", "88", "0.16"},
            {"WMT.N", "Walmart", Sector.CONSUMER_STAPLES, "US", "USD", "70", "26", "0.18"},
            {"HD.N", "Home Depot", Sector.CONSUMER_DISCRETIONARY, "US", "USD", "340", "13", "0.23"},
            {"XOM.N", "Exxon Mobil", Sector.ENERGY, "US", "USD", "110", "380", "0.24"},
            {"CVX.N", "Chevron", Sector.ENERGY, "US", "USD", "155", "360", "0.24"},
            {"LIN.N", "Linde", Sector.MATERIALS, "US", "USD", "440", "270", "0.20"},
            {"7203.T", "Toyota Motor", Sector.CONSUMER_DISCRETIONARY, "JP", "JPY", "25", "48", "0.26"},
            {"6758.T", "Sony Group", Sector.CONSUMER_DISCRETIONARY, "JP", "JPY", "85", "30", "0.27"},
            {"RY.TO", "Royal Bank of Canada", Sector.FINANCIALS, "CA", "CAD", "95", "5", "0.19"},
            {"BHP.AX", "BHP Group", Sector.MATERIALS, "AU", "AUD", "28", "420", "0.27"},
            {"NOVO-B.CO", "Novo Nordisk", Sector.HEALTH_CARE, "DK", "DKK", "120", "8", "0.30"},
            {"ROG.SW", "Roche Holding", Sector.HEALTH_CARE, "CH", "CHF", "250", "20", "0.17"}};

    private static final Object[][] WORLD_BENCHMARK = {
            {"AAPL.O", "6.2"}, {"MSFT.O", "6.0"}, {"NVDA.O", "5.3"}, {"AMZN.O", "3.4"}, {"GOOGL.O", "3.6"},
            {"META.O", "2.1"}, {"TSLA.O", "1.4"}, {"JPM.N", "1.4"}, {"V.N", "1.2"}, {"MA.N", "1.0"},
            {"UNH.N", "1.1"}, {"JNJ.N", "0.9"}, {"LLY.N", "1.6"}, {"PG.N", "0.9"}, {"KO.N", "0.7"},
            {"WMT.N", "0.9"}, {"HD.N", "0.8"}, {"XOM.N", "1.2"}, {"CVX.N", "0.8"}, {"LIN.N", "0.6"},
            {"7203.T", "0.9"}, {"6758.T", "0.6"}, {"RY.TO", "0.6"}, {"BHP.AX", "0.6"}, {"NOVO-B.CO", "1.0"},
            {"ROG.SW", "0.6"}, {"ASML.AS", "1.0"}, {"SAP.DE", "0.6"}, {"MC.PA", "0.6"}, {"NESN.SW", "0.7"},
            {"AZN.L", "0.7"}, {"TTE.PA", "0.5"}, {"SHEL.L", "0.7"}};

    private static final Object[][] CORE_POSITIONS = {
            {"ASML.AS", "9.5"}, {"SAP.DE", "8.5"}, {"MC.PA", "8"}, {"SIE.DE", "6.5"}, {"TTE.PA", "6"},
            {"ALV.DE", "3"}, {"SU.PA", "3"}, {"SAN.MC", "2"}, {"DTE.DE", "2"}, {"AI.PA", "3"},
            {"OR.PA", "3"}, {"SAN.PA", "3"}, {"IBE.MC", "3"}, {"UCG.MI", "2"}, {"SAF.PA", "2"},
            {"AIR.PA", "2.5"}, {"MUV2.DE", "2.5"}, {"BNP.PA", "2.5"}, {"CS.PA", "2.5"}, {"ENEL.MI", "2"},
            {"RMS.PA", "2"}, {"INGA.AS", "2"}, {"ISP.MI", "2"}, {"DG.PA", "1.5"}, {"BAS.DE", "1.5"},
            {"ABI.BR", "1.5"}, {"BATS.L", "2"}, {"NESN.SW", "3"}, {"AZN.L", "3"}, {"SHEL.L", "2"}};

    private static final Object[][] WORLD_POSITIONS = {
            {"AAPL.O", "8"}, {"MSFT.O", "8"}, {"NVDA.O", "6.5"}, {"GOOGL.O", "4.5"}, {"AMZN.O", "4"},
            {"META.O", "3"}, {"JPM.N", "3"}, {"V.N", "2.5"}, {"MA.N", "2"}, {"UNH.N", "2.5"},
            {"LLY.N", "3.5"}, {"JNJ.N", "2"}, {"PG.N", "2"}, {"WMT.N", "2"}, {"HD.N", "2"}, {"KO.N", "1.5"},
            {"ASML.AS", "4.5"}, {"SAP.DE", "3"}, {"MC.PA", "1.5"}, {"NESN.SW", "2.5"}, {"AZN.L", "2.5"},
            {"NOVO-B.CO", "3"}, {"ROG.SW", "2"}, {"7203.T", "2"}, {"6758.T", "1.5"}, {"RY.TO", "2"},
            {"TSLA.O", "1.5"}, {"SHEL.L", "0.5"}, {WORLD_ETF, "13"}};

    private DemoFunds() {
    }

    static void addTo(DemoDataset dataset) {
        registerWorldInstruments(dataset);
        Benchmark world = new Benchmark(WORLD_BENCHMARK_ID, "MSCI World (demo subset)", normalised(WORLD_BENCHMARK));
        dataset.fundHoldings().put(InstrumentId.of(WORLD_ETF), new FundHoldings(InstrumentId.of(WORLD_ETF), world.weights()));
        dataset.add(portfolio(CORE_ID, "Amundi Actions Europe Core", DemoDataset.BENCHMARK_ID, CORE_POSITIONS),
                dataset.benchmark(), coreMandate());
        dataset.add(portfolio(WORLD_ID, "Amundi Monde Climat", WORLD_BENCHMARK_ID, WORLD_POSITIONS), world, worldMandate());
    }

    private static Mandate coreMandate() {
        return new Mandate("UCITS core mandate", List.of(
                new ExclusionRule("SANCTIONS_RUSSIA", "No Russian issuer, look-through included", domiciledIn("RU")),
                new IssuerConcentrationRule(Weight.ofPercent("10")),
                new LargeExposuresRule(Weight.ofPercent("5"), Weight.ofPercent("40")),
                new CarbonIntensityRule(new BigDecimal("120")),
                new SectorDeviationRule(Weight.ofPercent("6"))));
    }

    private static Mandate worldMandate() {
        return new Mandate("Climate transition mandate", List.of(
                new ExclusionRule("NORMATIVE_EXCLUSIONS",
                        "No thermal coal, controversial weapons or tobacco, look-through included",
                        involvedIn(ControversialActivity.THERMAL_COAL)
                                .or(involvedIn(ControversialActivity.CONTROVERSIAL_WEAPONS))
                                .or(involvedIn(ControversialActivity.TOBACCO))),
                new ExclusionRule("SANCTIONS_RUSSIA", "No Russian issuer, look-through included", domiciledIn("RU")),
                new IssuerConcentrationRule(Weight.ofPercent("10")),
                new LargeExposuresRule(Weight.ofPercent("5"), Weight.ofPercent("40")),
                new CarbonIntensityRule(new BigDecimal("70")),
                new SectorDeviationRule(Weight.ofPercent("6"))));
    }

    private static Portfolio portfolio(PortfolioId id, String name, BenchmarkId benchmark, Object[][] holdings) {
        List<Position> positions = new ArrayList<>();
        Money invested = Money.ZERO;
        for (Object[] holding : holdings) {
            Money value = Money.millions((String) holding[1]);
            positions.add(new Position(InstrumentId.of((String) holding[0]), value));
            invested = invested.plus(value);
        }
        return new Portfolio(id, name, benchmark, Money.millions("100").minus(invested), positions);
    }

    /**
     * Rescales the illustrative subset so that it sums to exactly 100%, the remainder going to the first line.
     */
    private static Map<InstrumentId, Weight> normalised(Object[][] table) {
        BigDecimal total = BigDecimal.ZERO;
        for (Object[] row : table) {
            total = total.add(new BigDecimal((String) row[1]));
        }
        Map<InstrumentId, BigDecimal> percents = new LinkedHashMap<>();
        BigDecimal assigned = BigDecimal.ZERO;
        for (int i = 1; i < table.length; i++) {
            BigDecimal percent = new BigDecimal((String) table[i][1]).multiply(BigDecimal.valueOf(100))
                    .divide(total, 4, RoundingMode.HALF_EVEN);
            percents.put(InstrumentId.of((String) table[i][0]), percent);
            assigned = assigned.add(percent);
        }
        Map<InstrumentId, Weight> weights = new LinkedHashMap<>();
        weights.put(InstrumentId.of((String) table[0][0]), Weight.ofPercent(BigDecimal.valueOf(100).subtract(assigned)));
        percents.forEach((id, percent) -> weights.put(id, Weight.ofPercent(percent)));
        return weights;
    }

    private static void registerWorldInstruments(DemoDataset dataset) {
        for (Object[] row : WORLD_EQUITIES) {
            InstrumentId id = InstrumentId.of((String) row[0]);
            if (dataset.instruments().containsKey(id)) {
                throw new IllegalStateException("Duplicate demo instrument " + id);
            }
            dataset.instruments().put(id, new Instrument(id, (String) row[1], (String) row[1], AssetType.EQUITY,
                    (Sector) row[2], (String) row[3], (String) row[4], Money.eur((String) row[5]),
                    new BigDecimal((String) row[6]), new BigDecimal((String) row[7]), Set.of()));
        }
        InstrumentId etf = InstrumentId.of(WORLD_ETF);
        dataset.instruments().put(etf, new Instrument(etf, "Amundi MSCI World UCITS ETF", "Amundi", AssetType.FUND,
                Sector.DIVERSIFIED, "LU", "EUR", Money.eur("110"), BigDecimal.ZERO, new BigDecimal("0.18"), Set.of()));
    }
}
