package com.amundi.foa.pretrade.application.service;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.opinion.OpinionUnavailableException;
import com.amundi.foa.pretrade.application.port.in.MarketInsightQuery;
import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.application.port.in.RiskLensQuery;
import com.amundi.foa.pretrade.application.port.in.RiskLensReport;
import com.amundi.foa.pretrade.domain.compliance.ComplianceEngine;
import com.amundi.foa.pretrade.domain.market.Freshness;
import com.amundi.foa.pretrade.domain.market.FundamentalMetric;
import com.amundi.foa.pretrade.domain.model.AssetType;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.Position;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.opinion.LayerScore;
import com.amundi.foa.pretrade.domain.opinion.OpinionLayer;
import com.amundi.foa.pretrade.domain.opinion.OpinionScoring;
import com.amundi.foa.pretrade.domain.opinion.OpinionSource;
import com.amundi.foa.pretrade.domain.opinion.OpinionWeights;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import com.amundi.foa.pretrade.domain.risk.RiskMetrics;
import com.amundi.foa.pretrade.domain.simulation.SimulationEngine;
import com.amundi.foa.pretrade.domain.technical.TechnicalIndicators;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Collects measured evidence on the immutable shadow portfolio, keeping compliance authoritative. */
public class OpinionEvidenceService {
    private final PreTradeContextLoader contexts;
    private final SimulationEngine simulation;
    private final ComplianceEngine compliance;
    private final RiskLensQuery risk;
    private final MarketInsightQuery market;
    private final InstrumentCatalog catalog;

    public OpinionEvidenceService(PreTradeContextLoader contexts, SimulationEngine simulation, ComplianceEngine compliance,
                                  RiskLensQuery risk, MarketInsightQuery market, InstrumentCatalog catalog) {
        this.contexts = contexts;
        this.simulation = simulation;
        this.compliance = compliance;
        this.risk = risk;
        this.market = market;
        this.catalog = catalog;
    }

    public record Evidence(Portfolio current, Portfolio shadow, String complianceStatus, List<LayerScore> layers) {
        public Evidence {
            layers = List.copyOf(layers);
        }
    }

    public Evidence collect(String portfolioId, List<ProposedOrder> orders, OpinionWeights weights) {
        checkInterrupted();
        if (orders.size() > OrderRequestTranslator.MAX_ORDERS) {
            throw new InvalidRequestException("At most 20 orders per request");
        }
        PreTradeContext context = contexts.load(portfolioId);
        for (ProposedOrder order : orders) {
            if (order == null || order.amount().amount().compareTo(BigDecimal.ONE) < 0
                    || order.amount().amount().compareTo(new BigDecimal("1000000000")) > 0) {
                throw new InvalidRequestException("Order amount must be between 1 EUR and 1 bn EUR");
            }
            catalog.get(order.instrumentId());
        }
        Portfolio shadow = context.portfolio().apply(orders);
        if (!shadow.totalValue().isPositive()) {
            throw new InvalidRequestException("A positive portfolio value is required");
        }
        String verdict = compliance.check(shadow, context.benchmark(), context.mandate()).status().name();
        var simulated = simulation.simulate(context.portfolio(), context.benchmark(), orders);
        List<OrderRequest> requests = orders.stream().map(order -> new OrderRequest(order.side().name(),
                order.instrumentId().value(), order.amount().amount(), order.limitPrice() == null ? null : order.limitPrice().amount())).toList();
        RiskLensReport report = risk.riskLens(portfolioId, requests);
        checkInterrupted();
        LayerScore quant = quantitative(report, simulated.before().trackingErrorPercent().doubleValue(),
                simulated.after().trackingErrorPercent().doubleValue(), weights);
        List<Position> selected = selected(shadow, orders);
        double total = shadow.totalValue().amount().doubleValue();
        double selectedValue = selected.stream().mapToDouble(position -> position.marketValue().amount().doubleValue()).sum();
        LayerData news = new LayerData(OpinionLayer.NEWS, total, selectedValue);
        LayerData fundamentals = new LayerData(OpinionLayer.FUNDAMENTALS, total, selectedValue);
        LayerData technicals = new LayerData(OpinionLayer.TECHNICALS, total, selectedValue);
        for (Position position : selected) {
            checkInterrupted();
            collectNews(portfolioId, position, news);
            checkInterrupted();
            collectFundamentals(portfolioId, position, fundamentals);
            checkInterrupted();
            collectTechnicals(portfolioId, position, technicals);
        }
        return new Evidence(context.portfolio(), shadow, verdict, List.of(quant,
                news.finish(weights, "Sentiment des titres analysés, pondéré par leur valeur après simulation."),
                fundamentals.finish(weights, "Valorisation relative aux pairs comparables ; un prix inférieur ne garantit aucun rendement."),
                technicals.finish(weights, "Tendance et équilibre des indicateurs historiques des titres analysés.")));
    }

    private LayerScore quantitative(RiskLensReport report, double trackingBefore, double trackingAfter, OpinionWeights weights) {
        List<OpinionSource> sources = report.sources().stream().map(source -> new OpinionSource(source.instrumentId(),
                source.provider(), source.freshness(), source.asOf())).toList();
        Map<String, Double> metrics = new TreeMap<>();
        metrics.put("observations", (double) report.observations());
        if (report.status() != RiskLensReport.Status.OK || report.before() == null || report.after() == null) {
            return layer(OpinionLayer.QUANT_RISK, 50, weights, "Historique insuffisant ; score neutre conventionnel.", sources,
                    "UNAVAILABLE", metrics);
        }
        double[] before = riskValues(report.before(), trackingBefore);
        double[] after = riskValues(report.after(), trackingAfter);
        String[] names = {"volatility", "historicalVar95", "historicalCvar95", "trackingErrorPercent", "absoluteBeta", "maxDrawdown"};
        for (int index = 0; index < names.length; index++) {
            metrics.put(names[index] + "Before", before[index]);
            metrics.put(names[index] + "After", after[index]);
        }
        return layer(OpinionLayer.QUANT_RISK, OpinionScoring.quantitative(before, after), weights,
                "Variation du risque après simulation ; une variation neutre ne signifie pas un risque absolu faible.",
                sources, quality(sources), metrics);
    }

    private static double[] riskValues(RiskMetrics metrics, double tracking) {
        return new double[]{metrics.volatility(), metrics.historicalVar95(), metrics.historicalCvar95(), tracking,
                Math.abs(metrics.beta()), metrics.maxDrawdown()};
    }

    private List<Position> selected(Portfolio shadow, List<ProposedOrder> orders) {
        Set<InstrumentId> affected = new LinkedHashSet<>();
        orders.forEach(order -> affected.add(order.instrumentId()));
        List<Position> equities = shadow.positions().stream().filter(position -> catalog.get(position.instrumentId()).type() == AssetType.EQUITY)
                .sorted(Comparator.comparing((Position position) -> position.marketValue().amount()).reversed()
                        .thenComparing(position -> position.instrumentId().value())).toList();
        Map<InstrumentId, Position> selected = new LinkedHashMap<>();
        equities.stream().limit(MarketInsightQuery.ANALYSED_HOLDINGS).forEach(position -> selected.put(position.instrumentId(), position));
        equities.stream().filter(position -> affected.contains(position.instrumentId()))
                .forEach(position -> selected.put(position.instrumentId(), position));
        return List.copyOf(selected.values());
    }

    private void collectNews(String portfolioId, Position position, LayerData layer) {
        String id = position.instrumentId().value();
        List<MarketInsightQuery.InstrumentNews> lines = market.news(portfolioId, id, 7);
        if (lines.isEmpty()) {
            return;
        }
        var line = lines.get(0);
        layer.sources.add(new OpinionSource(id, line.provider(), line.freshness(), line.asOf()));
        List<Double> tones = line.items().stream().map(item -> item.tone()).filter(OpinionScoring::valid)
                .filter(tone -> tone >= -10 && tone <= 10).toList();
        layer.metrics.put(id + ".headlineCount", (double) line.items().size());
        layer.metrics.put(id + ".scoredToneCount", (double) tones.size());
        if (!tones.isEmpty()) {
            double tone = tones.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
            layer.metrics.put(id + ".meanTone", tone);
            layer.add(position, OpinionScoring.news(tone));
        }
    }

    private void collectFundamentals(String portfolioId, Position position, LayerData layer) {
        String id = position.instrumentId().value();
        List<MarketInsightQuery.FundamentalLine> lines = market.fundamentals(portfolioId, id);
        if (lines.isEmpty()) {
            return;
        }
        var line = lines.get(0);
        layer.sources.add(new OpinionSource(id, line.provider(), line.freshness(), line.asOf()));
        Double pe = number(line.metrics().get(FundamentalMetric.PRICE_EARNINGS));
        line.peerSources().forEach(peer -> layer.sources.add(new OpinionSource(peer.instrumentId(), peer.provider(),
                peer.freshness(), peer.asOf())));
        Double median = number(line.sectorMedian().get(FundamentalMetric.PRICE_EARNINGS));
        layer.put(id + ".priceEarnings", pe);
        layer.put(id + ".sectorMedianPriceEarnings", median);
        layer.metrics.put(id + ".sectorPeers", (double) line.sectorPeers());
        if (OpinionScoring.positive(pe) && OpinionScoring.positive(median) && line.sectorPeers() > 0) {
            layer.add(position, OpinionScoring.fundamental(pe, median));
        }
    }

    private void collectTechnicals(String portfolioId, Position position, LayerData layer) {
        String id = position.instrumentId().value();
        List<MarketInsightQuery.TechnicalLine> lines = market.technicals(portfolioId, id);
        if (lines.isEmpty()) {
            return;
        }
        var line = lines.get(0);
        layer.sources.add(new OpinionSource(id, line.provider(), line.freshness(), line.asOf()));
        TechnicalIndicators indicators = line.indicators();
        layer.put(id + ".sma50", indicators.sma50());
        layer.put(id + ".sma200", indicators.sma200());
        layer.put(id + ".rsi14", indicators.rsi14());
        layer.put(id + ".momentum3m", indicators.momentum3m());
        int available = (OpinionScoring.positive(indicators.sma50()) && OpinionScoring.positive(indicators.sma200()) ? 1 : 0)
                + (OpinionScoring.valid(indicators.momentum3m()) ? 1 : 0)
                + (OpinionScoring.valid(indicators.rsi14()) && indicators.rsi14() >= 0 && indicators.rsi14() <= 100 ? 1 : 0);
        layer.metrics.put(id + ".availableComponents", (double) available);
        if (available > 0) {
            layer.partial |= available < 3;
            layer.add(position, OpinionScoring.technical(indicators.sma50(), indicators.sma200(), indicators.rsi14(), indicators.momentum3m()));
        }
    }

    private static Double number(BigDecimal value) {
        return value == null ? null : value.doubleValue();
    }

    private static void checkInterrupted() {
        if (Thread.currentThread().isInterrupted()) {
            throw new OpinionUnavailableException();
        }
    }

    private static LayerScore layer(OpinionLayer layer, double score, OpinionWeights weights, String summary,
                                    List<OpinionSource> sources, String quality, Map<String, Double> metrics) {
        double weight = weights.weightFor(layer);
        return new LayerScore(layer, score, weight, OpinionScoring.round(score * weight / 100), summary, sources, quality, metrics);
    }

    private static String quality(List<OpinionSource> sources) {
        if (sources.isEmpty()) {
            return "UNAVAILABLE";
        }
        boolean demo = sources.stream().anyMatch(source -> source.freshness() == Freshness.DEMO);
        boolean live = sources.stream().anyMatch(source -> source.freshness() != Freshness.DEMO);
        if (demo && live) {
            return "MIXED";
        }
        if (demo) {
            return "DEMO";
        }
        return sources.stream().anyMatch(source -> source.freshness() == Freshness.STALE) ? "STALE" : "LIVE";
    }

    private static final class LayerData {
        private final OpinionLayer layer;
        private final double totalValue;
        private final double selectedValue;
        private final List<OpinionSource> sources = new ArrayList<>();
        private final Map<String, Double> metrics = new TreeMap<>();
        private double availableValue;
        private double weighted;
        private boolean partial;

        private LayerData(OpinionLayer layer, double totalValue, double selectedValue) {
            this.layer = layer;
            this.totalValue = totalValue;
            this.selectedValue = selectedValue;
        }

        private void add(Position position, double score) {
            double value = position.marketValue().amount().doubleValue();
            availableValue += value;
            weighted += score * value;
            metrics.put(position.instrumentId().value() + ".rawScore", score);
            metrics.put(position.instrumentId().value() + ".portfolioWeight", value / totalValue);
        }

        private void put(String key, Double value) {
            if (OpinionScoring.valid(value)) {
                metrics.put(key, value);
            }
        }

        private LayerScore finish(OpinionWeights weights, String summary) {
            metrics.put("representedPortfolioWeight", selectedValue / totalValue);
            metrics.put("availablePortfolioWeight", availableValue / totalValue);
            metrics.put("excludedPortfolioWeight", 1 - selectedValue / totalValue);
            metrics.put("coverage", selectedValue == 0 ? 0 : availableValue / selectedValue);
            String quality = availableValue == 0 ? "UNAVAILABLE"
                    : partial || availableValue < selectedValue ? "PARTIAL" : quality(sources);
            double score = availableValue == 0 ? 50 : OpinionScoring.round(weighted / availableValue);
            String explanation = availableValue == 0 ? "Données insuffisantes ; score neutre conventionnel."
                    : summary + " Couverture limitée aux actions directes sélectionnées ; fonds et liquidités exclus de cette couche.";
            return layer(layer, score, weights, explanation, sources, quality, metrics);
        }
    }
}
