package com.amundi.foa.pretrade.infrastructure.view;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * JSON views shared by the HTTP API, the language model tools and the UI widgets. Percentages are expressed
 * in percent (8.81 means 8.81%) and amounts in EUR.
 */
public final class Views {

    private Views() {
    }

    public record WeightView(String label, BigDecimal weightPct) {
    }

    public record HoldingView(String ticker, String name, String type, String sector, String country,
                              BigDecimal marketValueEur, BigDecimal weightPct, BigDecimal benchmarkWeightPct) {
    }

    public record PortfolioOverviewView(String portfolioId, String name, String benchmark, String mandate,
                                        BigDecimal aumEur, BigDecimal cashEur, BigDecimal cashWeightPct,
                                        BigDecimal trackingErrorPct, BigDecimal activeSharePct,
                                        List<HoldingView> holdings, List<WeightView> sectors,
                                        List<WeightView> benchmarkSectors) {
    }

    public record ContributionView(String ticker, String name, BigDecimal weightPct, String via) {
    }

    public record ExposureView(String portfolioId, String exposureType, String exposureValue, BigDecimal totalPct,
                               BigDecimal directPct, BigDecimal lookThroughPct, List<ContributionView> contributions) {
    }

    public record BreakdownView(String portfolioId, String exposureType, List<WeightView> weights) {
    }

    public record OrderView(String side, String ticker, String name, BigDecimal amountEur, BigDecimal limitPriceEur) {
    }

    public record DriftView(String ticker, String name, BigDecimal portfolioBeforePct, BigDecimal portfolioAfterPct,
                            BigDecimal benchmarkPct, BigDecimal activeBeforePct, BigDecimal activeAfterPct) {
    }

    public record SimulationView(String portfolioId, String benchmark, List<OrderView> orders,
                                 BigDecimal trackingErrorBeforePct, BigDecimal trackingErrorAfterPct,
                                 BigDecimal activeShareBeforePct, BigDecimal activeShareAfterPct,
                                 BigDecimal cashAfterEur, List<DriftView> drift) {
    }

    public record RuleView(String code, String description, boolean passed, String justification) {
    }

    public record ComplianceView(String portfolioId, String mandate, String status, List<RuleView> rules) {
    }

    public record DraftLineView(String side, String ticker, String name, long quantity, String orderType,
                                BigDecimal referencePriceEur, BigDecimal estimatedAmountEur, BigDecimal limitPriceEur) {
    }

    public record OrderDraftView(String draftId, String portfolioId, Instant createdAt, String status,
                                 String destination, List<DraftLineView> lines) {
    }

    public record ParameterView(String key, String label, BigDecimal value, BigDecimal min, BigDecimal max,
                                BigDecimal step, String unit) {
    }

    public record MandateRuleView(String code, String description, List<ParameterView> parameters) {
    }

    public record MandateView(String portfolioId, String name, List<MandateRuleView> rules) {
    }

    public record GaugeView(String code, String label, BigDecimal current, BigDecimal limit, String unit, String status) {
    }

    public record IssuerHeadroomView(String issuer, BigDecimal weightPct, BigDecimal limitPct, BigDecimal headroomPct,
                                     BigDecimal headroomEur) {
    }

    public record SectorDeviationView(String sector, BigDecimal portfolioPct, BigDecimal benchmarkPct, BigDecimal activePct) {
    }

    public record CockpitView(String portfolioId, String mandate, BigDecimal aumEur, List<GaugeView> gauges,
                              List<IssuerHeadroomView> issuers, List<SectorDeviationView> sectors, BigDecimal sectorBandPct) {
    }

    public record CapacityView(String portfolioId, String status, BigDecimal scalePercent, String requestedStatus,
                               List<RuleView> requestedViolations, List<OrderView> requestedOrders,
                               List<OrderView> maximalOrders, int evaluations) {
    }

    public record PortfolioSummaryView(String id, String name, String benchmark, String mandate, BigDecimal aumEur) {
    }

    public record InstrumentView(String ticker, String name, String issuer, String type, String sector, String country) {
    }

    public record ScenarioView(String name, List<OrderView> orders, String failure, String status,
                               List<RuleView> violations, BigDecimal trackingErrorPct, BigDecimal activeSharePct,
                               BigDecimal carbonIntensity, String largestIssuer, BigDecimal largestIssuerPct,
                               BigDecimal cashPct, BigDecimal turnoverPct) {
    }

    public record ScenarioComparisonView(String portfolioId, String mandate, ScenarioView baseline,
                                         List<ScenarioView> scenarios) {
    }

    public record ErrorView(String error) {
    }
}
