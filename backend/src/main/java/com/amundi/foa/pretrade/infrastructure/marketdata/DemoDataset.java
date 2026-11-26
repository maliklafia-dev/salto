package com.amundi.foa.pretrade.infrastructure.marketdata;

import static com.amundi.foa.pretrade.domain.compliance.InstrumentSpecifications.domiciledIn;
import static com.amundi.foa.pretrade.domain.compliance.InstrumentSpecifications.involvedIn;

import com.amundi.foa.pretrade.domain.compliance.CarbonIntensityRule;
import com.amundi.foa.pretrade.domain.compliance.ExclusionRule;
import com.amundi.foa.pretrade.domain.compliance.IssuerConcentrationRule;
import com.amundi.foa.pretrade.domain.compliance.SectorDeviationRule;
import com.amundi.foa.pretrade.domain.compliance.Mandate;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fictitious demo data. Prices, weights, carbon intensities and volatilities are illustrative only and do not
 * reflect real positions, index compositions or ESG ratings.
 */
public final class DemoDataset {

    public static final PortfolioId PORTFOLIO_ID = PortfolioId.of("AMUNDI-EUR-ISR");
    public static final BenchmarkId BENCHMARK_ID = BenchmarkId.of("SX5E");
    public static final String EURO_STOXX_50_ETF = "C50.PA";
    public static final String ENERGY_ETF = "ENRG.PA";
    public static final String MATERIALS_ETF = "MATR.PA";

    private final Map<InstrumentId, Instrument> instruments = new LinkedHashMap<>();
    private final Map<InstrumentId, FundHoldings> fundHoldings = new LinkedHashMap<>();
    private final Map<PortfolioId, Portfolio> portfolios = new LinkedHashMap<>();
    private final Map<PortfolioId, Mandate> mandates = new LinkedHashMap<>();
    private final Map<BenchmarkId, Benchmark> benchmarks = new LinkedHashMap<>();
    private final Benchmark benchmark;
    private final Portfolio portfolio;
    private final Mandate mandate;

    public DemoDataset() {
        registerEquities();
        registerFunds();
        benchmark = new Benchmark(BENCHMARK_ID, "Euro Stoxx 50", weights(EURO_STOXX_50));
        fundHoldings.put(InstrumentId.of(EURO_STOXX_50_ETF), new FundHoldings(InstrumentId.of(EURO_STOXX_50_ETF), benchmark.weights()));
        fundHoldings.put(InstrumentId.of(ENERGY_ETF), new FundHoldings(InstrumentId.of(ENERGY_ETF), weights(ENERGY_ETF_COMPOSITION)));
        fundHoldings.put(InstrumentId.of(MATERIALS_ETF), new FundHoldings(InstrumentId.of(MATERIALS_ETF), weights(MATERIALS_ETF_COMPOSITION)));
        portfolio = new Portfolio(PORTFOLIO_ID, "Amundi Actions Europe ISR", BENCHMARK_ID, Money.millions("4"), positions());
        mandate = new Mandate("SRI label mandate (ISR)", List.of(
                new ExclusionRule("NORMATIVE_EXCLUSIONS",
                        "No thermal coal, controversial weapons or tobacco, look-through included",
                        involvedIn(ControversialActivity.THERMAL_COAL)
                                .or(involvedIn(ControversialActivity.CONTROVERSIAL_WEAPONS))
                                .or(involvedIn(ControversialActivity.TOBACCO))),
                new ExclusionRule("SANCTIONS_RUSSIA", "No Russian issuer, look-through included", domiciledIn("RU")),
                new IssuerConcentrationRule(Weight.ofPercent("10")),
                new CarbonIntensityRule(),
                new SectorDeviationRule(Weight.ofPercent("8"))));
        add(portfolio, benchmark, mandate);
        DemoFunds.addTo(this);
    }

    void add(Portfolio fund, Benchmark fundBenchmark, Mandate fundMandate) {
        portfolios.put(fund.id(), fund);
        benchmarks.put(fundBenchmark.id(), fundBenchmark);
        mandates.put(fund.id(), fundMandate);
    }

    public Map<PortfolioId, Portfolio> portfolios() {
        return portfolios;
    }

    public Map<BenchmarkId, Benchmark> benchmarks() {
        return benchmarks;
    }

    public Map<PortfolioId, Mandate> mandates() {
        return mandates;
    }

    public Map<InstrumentId, Instrument> instruments() {
        return instruments;
    }

    public Map<InstrumentId, FundHoldings> fundHoldings() {
        return fundHoldings;
    }

    public Benchmark benchmark() {
        return benchmark;
    }

    public Portfolio portfolio() {
        return portfolio;
    }

    public Mandate mandate() {
        return mandate;
    }

    private static final Object[][] EURO_STOXX_50 = {
            {"ASML.AS", "9.0"}, {"SAP.DE", "7.0"}, {"SIE.DE", "5.0"}, {"MC.PA", "4.5"}, {"ALV.DE", "4.0"},
            {"SU.PA", "4.0"}, {"TTE.PA", "3.5"}, {"SAN.MC", "3.5"}, {"DTE.DE", "3.5"}, {"AI.PA", "3.0"},
            {"OR.PA", "3.0"}, {"SAN.PA", "3.0"}, {"IBE.MC", "3.0"}, {"UCG.MI", "3.0"}, {"SAF.PA", "3.0"},
            {"AIR.PA", "2.8"}, {"MUV2.DE", "2.8"}, {"BNP.PA", "2.6"}, {"CS.PA", "2.5"}, {"ENEL.MI", "2.4"},
            {"RMS.PA", "2.2"}, {"INGA.AS", "2.2"}, {"ISP.MI", "2.0"}, {"DG.PA", "1.9"}, {"BAS.DE", "1.8"},
            {"ABI.BR", "1.8"}, {"MBG.DE", "1.6"}, {"ADS.DE", "1.5"}, {"DB1.DE", "1.5"}, {"PRX.AS", "1.5"},
            {"BAYN.DE", "1.4"}, {"AD.AS", "1.4"}, {"BMW.DE", "1.3"}, {"ENI.MI", "1.2"}, {"VOW3.DE", "1.2"},
            {"KER.PA", "0.4"}};

    private static final Object[][] ENERGY_ETF_COMPOSITION = {
            {"SHEL.L", "25"}, {"TTE.PA", "20"}, {"BP.L", "13"}, {"ENI.MI", "10"}, {"EQNR.OL", "10"},
            {"REP.MC", "7"}, {"GALP.LS", "5"}, {"OMV.VI", "5"}, {"NESTE.HE", "5"}};

    private static final Object[][] MATERIALS_ETF_COMPOSITION = {
            {"AI.PA", "15"}, {"RIO.L", "14"}, {"GLEN.L", "12"}, {"BAS.DE", "10"}, {"HOLN.SW", "10"},
            {"SIKA.SW", "9"}, {"AAL.L", "8"}, {"CRH.L", "8"}, {"UPM.HE", "8"}, {"STERV.HE", "6"}};

    private static List<Position> positions() {
        Object[][] holdings = {
                {"MC.PA", "8"}, {"TTE.PA", "7"}, {"ASML.AS", "6"}, {"SAP.DE", "5"}, {"SU.PA", "5"},
                {"IBE.MC", "5"}, {"SAN.PA", "4"}, {"ALV.DE", "4"}, {"OR.PA", "4"}, {"SIE.DE", "4"},
                {"INGA.AS", "4"}, {"BNP.PA", "3"}, {"DTE.DE", "3"}, {"CS.PA", "3"}, {"MUV2.DE", "3"},
                {"NESN.SW", "3"}, {"AZN.L", "3"}, {EURO_STOXX_50_ETF, "18"}, {ENERGY_ETF, "4"}};
        List<Position> positions = new ArrayList<>();
        for (Object[] holding : holdings) {
            positions.add(new Position(InstrumentId.of((String) holding[0]), Money.millions((String) holding[1])));
        }
        return positions;
    }

    private static Map<InstrumentId, Weight> weights(Object[][] table) {
        Map<InstrumentId, Weight> weights = new LinkedHashMap<>();
        for (Object[] row : table) {
            weights.put(InstrumentId.of((String) row[0]), Weight.ofPercent((String) row[1]));
        }
        return weights;
    }

    private void registerEquities() {
        equity("ASML.AS", "ASML Holding", "ASML", Sector.INFORMATION_TECHNOLOGY, "NL", "EUR", "650", "6", "0.32");
        equity("SAP.DE", "SAP", "SAP", Sector.INFORMATION_TECHNOLOGY, "DE", "EUR", "230", "5", "0.26");
        equity("SIE.DE", "Siemens", "Siemens", Sector.INDUSTRIALS, "DE", "EUR", "190", "15", "0.24");
        equity("MC.PA", "LVMH Moet Hennessy Louis Vuitton", "LVMH", Sector.CONSUMER_DISCRETIONARY, "FR", "EUR", "560", "8", "0.28");
        equity("ALV.DE", "Allianz", "Allianz", Sector.FINANCIALS, "DE", "EUR", "300", "2", "0.20");
        equity("SU.PA", "Schneider Electric", "Schneider Electric", Sector.INDUSTRIALS, "FR", "EUR", "230", "10", "0.25");
        equity("TTE.PA", "TotalEnergies", "TotalEnergies", Sector.ENERGY, "FR", "EUR", "55", "230", "0.24");
        equity("SAN.MC", "Banco Santander", "Banco Santander", Sector.FINANCIALS, "ES", "EUR", "5.5", "2", "0.27");
        equity("DTE.DE", "Deutsche Telekom", "Deutsche Telekom", Sector.COMMUNICATION_SERVICES, "DE", "EUR", "30", "30", "0.18");
        equity("AI.PA", "Air Liquide", "Air Liquide", Sector.MATERIALS, "FR", "EUR", "165", "650", "0.19");
        equity("OR.PA", "L'Oreal", "L'Oreal", Sector.CONSUMER_STAPLES, "FR", "EUR", "380", "12", "0.21");
        equity("SAN.PA", "Sanofi", "Sanofi", Sector.HEALTH_CARE, "FR", "EUR", "95", "20", "0.19");
        equity("IBE.MC", "Iberdrola", "Iberdrola", Sector.UTILITIES, "ES", "EUR", "13", "120", "0.17");
        equity("UCG.MI", "UniCredit", "UniCredit", Sector.FINANCIALS, "IT", "EUR", "45", "2", "0.30");
        equity("SAF.PA", "Safran", "Safran", Sector.INDUSTRIALS, "FR", "EUR", "230", "20", "0.25");
        equity("AIR.PA", "Airbus", "Airbus", Sector.INDUSTRIALS, "FR", "EUR", "160", "25", "0.27");
        equity("MUV2.DE", "Munich Re", "Munich Re", Sector.FINANCIALS, "DE", "EUR", "480", "1", "0.19");
        equity("BNP.PA", "BNP Paribas", "BNP Paribas", Sector.FINANCIALS, "FR", "EUR", "65", "1", "0.26");
        equity("CS.PA", "AXA", "AXA", Sector.FINANCIALS, "FR", "EUR", "37", "2", "0.22");
        equity("ENEL.MI", "Enel", "Enel", Sector.UTILITIES, "IT", "EUR", "7", "380", "0.18");
        equity("RMS.PA", "Hermes International", "Hermes", Sector.CONSUMER_DISCRETIONARY, "FR", "EUR", "2200", "6", "0.26");
        equity("INGA.AS", "ING Groep", "ING", Sector.FINANCIALS, "NL", "EUR", "17", "1", "0.26");
        equity("ISP.MI", "Intesa Sanpaolo", "Intesa Sanpaolo", Sector.FINANCIALS, "IT", "EUR", "4.5", "1", "0.25");
        equity("DG.PA", "Vinci", "Vinci", Sector.INDUSTRIALS, "FR", "EUR", "115", "80", "0.20");
        equity("BAS.DE", "BASF", "BASF", Sector.MATERIALS, "DE", "EUR", "45", "520", "0.24");
        equity("ABI.BR", "Anheuser-Busch InBev", "AB InBev", Sector.CONSUMER_STAPLES, "BE", "EUR", "55", "70", "0.23");
        equity("MBG.DE", "Mercedes-Benz Group", "Mercedes-Benz", Sector.CONSUMER_DISCRETIONARY, "DE", "EUR", "60", "35", "0.27");
        equity("ADS.DE", "adidas", "adidas", Sector.CONSUMER_DISCRETIONARY, "DE", "EUR", "200", "10", "0.30");
        equity("DB1.DE", "Deutsche Boerse", "Deutsche Boerse", Sector.FINANCIALS, "DE", "EUR", "230", "3", "0.18");
        equity("PRX.AS", "Prosus", "Prosus", Sector.CONSUMER_DISCRETIONARY, "NL", "EUR", "50", "2", "0.33");
        equity("BAYN.DE", "Bayer", "Bayer", Sector.HEALTH_CARE, "DE", "EUR", "25", "60", "0.34");
        equity("AD.AS", "Ahold Delhaize", "Ahold Delhaize", Sector.CONSUMER_STAPLES, "NL", "EUR", "33", "40", "0.17");
        equity("BMW.DE", "BMW", "BMW", Sector.CONSUMER_DISCRETIONARY, "DE", "EUR", "80", "40", "0.26");
        equity("ENI.MI", "Eni", "Eni", Sector.ENERGY, "IT", "EUR", "14", "220", "0.23");
        equity("VOW3.DE", "Volkswagen", "Volkswagen", Sector.CONSUMER_DISCRETIONARY, "DE", "EUR", "95", "50", "0.29");
        equity("KER.PA", "Kering", "Kering", Sector.CONSUMER_DISCRETIONARY, "FR", "EUR", "220", "6", "0.35");
        equity("NESN.SW", "Nestle", "Nestle", Sector.CONSUMER_STAPLES, "CH", "CHF", "85", "40", "0.15");
        equity("AZN.L", "AstraZeneca", "AstraZeneca", Sector.HEALTH_CARE, "GB", "GBP", "130", "25", "0.20");
        equity("SHEL.L", "Shell", "Shell", Sector.ENERGY, "GB", "GBP", "31", "210", "0.24");
        equity("BP.L", "BP", "BP", Sector.ENERGY, "GB", "GBP", "4.8", "200", "0.27");
        equity("EQNR.OL", "Equinor", "Equinor", Sector.ENERGY, "NO", "NOK", "22", "180", "0.28");
        equity("REP.MC", "Repsol", "Repsol", Sector.ENERGY, "ES", "EUR", "12", "260", "0.27");
        equity("GALP.LS", "Galp Energia", "Galp Energia", Sector.ENERGY, "PT", "EUR", "16", "240", "0.29");
        equity("OMV.VI", "OMV", "OMV", Sector.ENERGY, "AT", "EUR", "40", "300", "0.25");
        equity("NESTE.HE", "Neste", "Neste", Sector.ENERGY, "FI", "EUR", "12", "150", "0.38");
        equity("RIO.L", "Rio Tinto", "Rio Tinto", Sector.MATERIALS, "GB", "GBP", "55", "480", "0.26");
        equity("GLEN.L", "Glencore", "Glencore", Sector.MATERIALS, "GB", "GBP", "4", "420", "0.31", ControversialActivity.THERMAL_COAL);
        equity("HOLN.SW", "Holcim", "Holcim", Sector.MATERIALS, "CH", "CHF", "85", "1500", "0.22");
        equity("SIKA.SW", "Sika", "Sika", Sector.MATERIALS, "CH", "CHF", "230", "60", "0.27");
        equity("AAL.L", "Anglo American", "Anglo American", Sector.MATERIALS, "GB", "GBP", "26", "450", "0.35");
        equity("CRH.L", "CRH", "CRH", Sector.MATERIALS, "IE", "EUR", "85", "900", "0.26");
        equity("UPM.HE", "UPM-Kymmene", "UPM-Kymmene", Sector.MATERIALS, "FI", "EUR", "25", "280", "0.25");
        equity("STERV.HE", "Stora Enso", "Stora Enso", Sector.MATERIALS, "FI", "EUR", "9", "250", "0.27");
        equity("LKOH.MM", "Lukoil", "Lukoil", Sector.ENERGY, "RU", "RUB", "60", "350", "0.45");
        equity("GAZP.MM", "Gazprom", "Gazprom", Sector.ENERGY, "RU", "RUB", "1.5", "500", "0.50");
        equity("BA.L", "BAE Systems", "BAE Systems", Sector.INDUSTRIALS, "GB", "GBP", "20", "20", "0.22", ControversialActivity.CONTROVERSIAL_WEAPONS);
        equity("BATS.L", "British American Tobacco", "British American Tobacco", Sector.CONSUMER_STAPLES, "GB", "GBP", "35", "30", "0.21", ControversialActivity.TOBACCO);
    }

    private void registerFunds() {
        fund(EURO_STOXX_50_ETF, "Amundi Euro Stoxx 50 UCITS ETF", "140");
        fund(ENERGY_ETF, "Amundi MSCI Europe Energy UCITS ETF", "300");
        fund(MATERIALS_ETF, "Amundi MSCI Europe Materials UCITS ETF", "250");
    }

    private void equity(String ticker, String name, String issuer, Sector sector, String country, String currency,
                        String price, String carbonIntensity, String volatility, ControversialActivity... activities) {
        Instrument instrument = new Instrument(InstrumentId.of(ticker), name, issuer, AssetType.EQUITY, sector, country,
                currency, Money.eur(price), new BigDecimal(carbonIntensity), new BigDecimal(volatility),
                Set.copyOf(Arrays.asList(activities)));
        instruments.put(instrument.id(), instrument);
    }

    private void fund(String ticker, String name, String price) {
        Instrument instrument = new Instrument(InstrumentId.of(ticker), name, "Amundi", AssetType.FUND, Sector.DIVERSIFIED,
                "LU", "EUR", Money.eur(price), BigDecimal.ZERO, new BigDecimal("0.20"), Set.of());
        instruments.put(instrument.id(), instrument);
    }
}
