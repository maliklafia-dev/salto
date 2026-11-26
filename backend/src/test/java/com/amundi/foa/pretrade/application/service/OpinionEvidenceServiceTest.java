package com.amundi.foa.pretrade.application.service;

import com.amundi.foa.pretrade.application.port.in.MarketInsightQuery;
import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.application.port.in.RiskLensReport;
import com.amundi.foa.pretrade.domain.MarketFixture;
import com.amundi.foa.pretrade.domain.compliance.ComplianceEngine;
import com.amundi.foa.pretrade.domain.compliance.IssuerConcentrationRule;
import com.amundi.foa.pretrade.domain.compliance.Mandate;
import com.amundi.foa.pretrade.domain.lookthrough.LookThroughEngine;
import com.amundi.foa.pretrade.domain.market.Freshness;
import com.amundi.foa.pretrade.domain.market.FundamentalMetric;
import com.amundi.foa.pretrade.domain.market.NewsItem;
import com.amundi.foa.pretrade.domain.market.Provenance;
import com.amundi.foa.pretrade.domain.model.Benchmark;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.model.Weight;
import com.amundi.foa.pretrade.domain.opinion.LayerScore;
import com.amundi.foa.pretrade.domain.opinion.OpinionLayer;
import com.amundi.foa.pretrade.domain.opinion.OpinionWeights;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import com.amundi.foa.pretrade.domain.risk.RiskMetrics;
import com.amundi.foa.pretrade.domain.simulation.SectorCorrelationRiskModel;
import com.amundi.foa.pretrade.domain.simulation.SimulationEngine;
import com.amundi.foa.pretrade.domain.technical.TechnicalIndicators;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static com.amundi.foa.pretrade.domain.MarketFixture.ALPHA;
import static com.amundi.foa.pretrade.domain.MarketFixture.BRAVO;
import static org.assertj.core.api.Assertions.assertThat;

class OpinionEvidenceServiceTest {

    private static final Instant AS_OF = Instant.parse("2026-11-02T10:00:00Z");

    @Test
    void quantitative_score_uses_five_changed_risks_and_the_real_unchanged_tracking_error() {
        Fixture fixture = new Fixture();
        fixture.report = riskReport(riskMetrics(1), riskMetrics(1.2));
        List<ProposedOrder> orders = List.of(ProposedOrder.sell(ALPHA, Money.millions("50")),
                ProposedOrder.buy(BRAVO, Money.millions("50")));

        var evidence = fixture.collect(orders, OpinionWeights.DEFAULT);
        LayerScore quant = layer(evidence, OpinionLayer.QUANT_RISK);

        // Reversing active weights around a 50/50 benchmark leaves a'Cov*a unchanged.
        assertThat(quant.metrics().get("trackingErrorPercentAfter"))
                .isEqualTo(quant.metrics().get("trackingErrorPercentBefore"));
        assertThat(quant.metrics().get("volatilityBefore")).isEqualTo(0.1);
        assertThat(quant.metrics().get("volatilityAfter")).isEqualTo(0.12);
        assertThat(quant.rawScore()).isEqualTo(41.67);
        assertThat(fixture.forwardedOrders).extracting(OrderRequest::side).containsExactly("SELL", "BUY");
        assertThat(fixture.forwardedOrders).extracting(OrderRequest::instrument).containsExactly("ALPHA", "BRAVO");
    }

    @Test
    void news_scores_use_post_trade_position_weights_instead_of_equal_issuer_weights() {
        var evidence = new Fixture().baseline();
        LayerScore news = layer(evidence, OpinionLayer.NEWS);

        assertThat(news.metrics().get("ALPHA.meanTone")).isEqualTo(2);
        assertThat(news.metrics().get("BRAVO.meanTone")).isEqualTo(-2);
        assertThat(news.metrics().get("ALPHA.portfolioWeight")).isEqualTo(0.75);
        assertThat(news.metrics().get("BRAVO.portfolioWeight")).isEqualTo(0.25);
        assertThat(news.rawScore()).isEqualTo(55);
        assertThat(news.weightedContribution()).isEqualTo(13.75);
    }

    @Test
    void fundamental_scores_combine_independent_valuation_references_at_seventy_five_twenty_five_weights() {
        LayerScore fundamentals = layer(new Fixture().baseline(), OpinionLayer.FUNDAMENTALS);

        assertThat(fundamentals.metrics().get("ALPHA.priceEarnings")).isEqualTo(15);
        assertThat(fundamentals.metrics().get("ALPHA.sectorMedianPriceEarnings")).isEqualTo(20);
        assertThat(fundamentals.metrics().get("ALPHA.rawScore")).isEqualTo(62.5);
        assertThat(fundamentals.metrics().get("BRAVO.rawScore")).isEqualTo(25);
        assertThat(fundamentals.rawScore()).isEqualTo(53.13);
        assertThat(fundamentals.weightedContribution()).isEqualTo(13.28);
    }

    @Test
    void technical_scores_combine_trend_momentum_and_rsi_before_position_weighting() {
        LayerScore technicals = layer(new Fixture().baseline(), OpinionLayer.TECHNICALS);

        assertThat(technicals.metrics().get("ALPHA.rawScore")).isEqualTo(75);
        assertThat(technicals.metrics().get("BRAVO.rawScore")).isEqualTo(45);
        assertThat(technicals.metrics().get("ALPHA.availableComponents")).isEqualTo(3);
        assertThat(technicals.rawScore()).isEqualTo(67.5);
        assertThat(technicals.metrics().get("coverage")).isEqualTo(1);
        assertThat(layer(new Fixture().baseline(), OpinionLayer.QUANT_RISK).rawScore()).isEqualTo(50);
    }

    @Test
    void a_full_exit_removes_the_sold_issuer_from_market_analysis_without_mutating_the_portfolio() {
        Fixture fixture = new Fixture();

        var evidence = fixture.collect(List.of(ProposedOrder.sell(ALPHA, Money.millions("75")),
                ProposedOrder.buy(BRAVO, Money.millions("75"))), OpinionWeights.DEFAULT);

        assertThat(fixture.market.requestedInstruments).containsExactly("BRAVO", "BRAVO", "BRAVO");
        assertThat(evidence.current().marketValueOf(ALPHA)).isEqualTo(Money.millions("75"));
        assertThat(evidence.shadow().positionOf(ALPHA)).isEmpty();
        assertThat(fixture.portfolio.marketValueOf(ALPHA)).isEqualTo(Money.millions("75"));
        assertThat(layer(evidence, OpinionLayer.NEWS).rawScore()).isEqualTo(40);
        assertThat(layer(evidence, OpinionLayer.FUNDAMENTALS).rawScore()).isEqualTo(25);
        assertThat(layer(evidence, OpinionLayer.TECHNICALS).rawScore()).isEqualTo(45);
    }

    @Test
    void unavailable_risk_and_market_data_are_explicit_neutral_placeholders() {
        Fixture fixture = new Fixture();
        fixture.report = new RiskLensReport(MarketFixture.PORTFOLIO_ID.value(), RiskLensReport.Status.INSUFFICIENT_DATA,
                10, null, null, List.of(), List.of());
        fixture.market.news.clear();
        fixture.market.fundamentals.clear();
        fixture.market.technicals.clear();

        var evidence = fixture.baseline();

        assertThat(evidence.layers()).hasSize(4).allSatisfy(layer -> {
            assertThat(layer.rawScore()).isEqualTo(50);
            assertThat(layer.dataQuality()).isEqualTo("UNAVAILABLE");
            assertThat(layer.summary()).contains("neutre");
        });
        assertThat(layer(evidence, OpinionLayer.NEWS).metrics().get("coverage")).isZero();
    }

    @Test
    void a_missing_issuer_reports_partial_coverage_and_reweights_only_available_measurements() {
        Fixture fixture = new Fixture();
        fixture.market.fundamentals.remove("BRAVO");

        LayerScore fundamentals = layer(fixture.baseline(), OpinionLayer.FUNDAMENTALS);

        assertThat(fundamentals.rawScore()).isEqualTo(62.5);
        assertThat(fundamentals.dataQuality()).isEqualTo("PARTIAL");
        assertThat(fundamentals.metrics().get("coverage")).isEqualTo(0.75);
        assertThat(fundamentals.metrics().get("representedPortfolioWeight")).isEqualTo(1);
        assertThat(fundamentals.metrics().get("availablePortfolioWeight")).isEqualTo(0.75);
    }

    @Test
    void partial_technical_components_are_visible_and_do_not_fabricate_a_missing_rsi() {
        Fixture fixture = new Fixture();
        fixture.market.technicals.put("ALPHA", technical("ALPHA", Freshness.STALE,
                new TechnicalIndicators(261, 110, 110.0, 100.0, null, 0.08, null,
                        TechnicalIndicators.Trend.ABOVE_200_DAY_AVERAGE)));

        LayerScore technicals = layer(fixture.baseline(), OpinionLayer.TECHNICALS);

        assertThat(technicals.rawScore()).isEqualTo(65.63);
        assertThat(technicals.dataQuality()).isEqualTo("PARTIAL");
        assertThat(technicals.metrics().get("ALPHA.availableComponents")).isEqualTo(2);
        assertThat(technicals.metrics()).doesNotContainKey("ALPHA.rsi14");
        assertThat(technicals.sources()).anySatisfy(source -> {
            assertThat(source.instrumentId()).isEqualTo("ALPHA");
            assertThat(source.freshness()).isEqualTo(Freshness.STALE);
        });
    }

    @Test
    void stale_sector_peer_provenance_is_preserved_in_the_fundamental_layer() {
        Fixture fixture = new Fixture();
        var original = fixture.market.fundamentals.get("ALPHA");
        fixture.market.fundamentals.put("ALPHA", new MarketInsightQuery.FundamentalLine(original.instrumentId(), original.name(),
                original.sector(), original.provider(), original.freshness(), original.asOf(), original.metrics(),
                original.sectorMedian(), 2, "LIVE_PEERS", List.of(new MarketInsightQuery.FundamentalSource(
                        "SECTOR-PEER", "peer-feed", Freshness.STALE, AS_OF.minusSeconds(86400)))));

        LayerScore fundamentals = layer(fixture.baseline(), OpinionLayer.FUNDAMENTALS);

        assertThat(fundamentals.dataQuality()).isEqualTo("STALE");
        assertThat(fundamentals.sources()).anySatisfy(source -> {
            assertThat(source.instrumentId()).isEqualTo("SECTOR-PEER");
            assertThat(source.provider()).isEqualTo("peer-feed");
            assertThat(source.freshness()).isEqualTo(Freshness.STALE);
            assertThat(source.asOf()).isEqualTo(AS_OF.minusSeconds(86400));
        });
    }

    @Test
    void combined_live_and_demo_inputs_are_marked_mixed_without_losing_source_identity() {
        Fixture fixture = new Fixture();
        fixture.market.news.put("BRAVO", news("BRAVO", -2, Freshness.DEMO));

        LayerScore news = layer(fixture.baseline(), OpinionLayer.NEWS);

        assertThat(news.rawScore()).isEqualTo(55);
        assertThat(news.dataQuality()).isEqualTo("MIXED");
        assertThat(news.sources()).extracting(source -> source.freshness())
                .containsExactly(Freshness.LIVE, Freshness.DEMO);
        assertThat(news.sources()).extracting(source -> source.instrumentId()).containsExactly("ALPHA", "BRAVO");
    }

    @Test
    void changing_opinion_weights_cannot_change_a_real_mandate_rejection() {
        Fixture fixture = new Fixture();
        List<ProposedOrder> orders = List.of(ProposedOrder.sell(ALPHA, Money.millions("75")),
                ProposedOrder.buy(BRAVO, Money.millions("75")));

        var defaultWeights = fixture.collect(orders, OpinionWeights.DEFAULT);
        var newsOnly = fixture.collect(orders, new OpinionWeights(0, 100, 0, 0));

        assertThat(fixture.compliance.check(defaultWeights.shadow(), fixture.benchmark, fixture.mandate).status().name())
                .isEqualTo("REJECTED");
        assertThat(defaultWeights.complianceStatus()).isEqualTo("REJECTED");
        assertThat(newsOnly.complianceStatus()).isEqualTo("REJECTED");
        assertThat(layer(defaultWeights, OpinionLayer.NEWS).weightedContribution()).isEqualTo(10);
        assertThat(layer(newsOnly, OpinionLayer.NEWS).weightedContribution()).isEqualTo(40);
        assertThat(newsOnly.shadow()).isEqualTo(defaultWeights.shadow());
    }

    private static LayerScore layer(OpinionEvidenceService.Evidence evidence, OpinionLayer layer) {
        return evidence.layers().stream().filter(score -> score.layer() == layer).findFirst().orElseThrow();
    }

    private static RiskLensReport riskReport(RiskMetrics before, RiskMetrics after) {
        return new RiskLensReport(MarketFixture.PORTFOLIO_ID.value(), RiskLensReport.Status.OK, 260, before, after,
                List.of(new RiskLensReport.SeriesSource("ALPHA", "risk-feed", Freshness.LIVE, AS_OF, 261),
                        new RiskLensReport.SeriesSource("BRAVO", "risk-feed", Freshness.LIVE, AS_OF, 261)), List.of());
    }

    private static RiskMetrics riskMetrics(double scale) {
        return new RiskMetrics(260, 0.1 * scale, 0.02 * scale, 0.04 * scale, 0.03 * scale, 0.05 * scale,
                0.02 * scale, 0.04 * scale, 0.06 * scale, 0.12 * scale, scale, 0.2 * scale, Map.of());
    }

    private static MarketInsightQuery.InstrumentNews news(String instrument, double tone, Freshness freshness) {
        return new MarketInsightQuery.InstrumentNews(instrument, instrument, "news-feed", freshness, AS_OF,
                List.of(new NewsItem(instrument + "-headline", "Measured headline", "", "", "outlet", AS_OF,
                        tone, new Provenance("news-feed", freshness != Freshness.DEMO, AS_OF))));
    }

    private static MarketInsightQuery.FundamentalLine fundamental(String instrument, String pe) {
        return new MarketInsightQuery.FundamentalLine(instrument, instrument, "TEST-SECTOR", "fundamental-feed",
                Freshness.LIVE, AS_OF, Map.of(FundamentalMetric.PRICE_EARNINGS, new BigDecimal(pe)),
                Map.of(FundamentalMetric.PRICE_EARNINGS, new BigDecimal("20")), 1, "LIVE_PEERS",
                List.of(new MarketInsightQuery.FundamentalSource(instrument, "fundamental-feed", Freshness.LIVE, AS_OF)));
    }

    private static MarketInsightQuery.TechnicalLine technical(String instrument, Freshness freshness, TechnicalIndicators indicators) {
        return new MarketInsightQuery.TechnicalLine(instrument, instrument, "technical-feed", freshness, AS_OF, indicators);
    }

    private static final class Fixture {
        private final InstrumentCatalog catalog = MarketFixture.catalog();
        private final Portfolio portfolio = MarketFixture.portfolio("0", ALPHA, "75", BRAVO, "25");
        private final Benchmark benchmark = new Benchmark(MarketFixture.BENCHMARK_ID, "Balanced reference",
                Map.of(ALPHA, Weight.ofPercent("50"), BRAVO, Weight.ofPercent("50")));
        private final Mandate mandate = new Mandate("Issuer boundary", List.of(new IssuerConcentrationRule(Weight.ofPercent("80"))));
        private final LookThroughEngine lookThrough = new LookThroughEngine(catalog);
        private final SimulationEngine simulation = new SimulationEngine(lookThrough, catalog, SectorCorrelationRiskModel.standard());
        private final ComplianceEngine compliance = new ComplianceEngine(lookThrough, catalog);
        private final ScriptedInsights market = new ScriptedInsights();
        private RiskLensReport report = riskReport(riskMetrics(1), riskMetrics(1));
        private List<OrderRequest> forwardedOrders = List.of();
        private final OpinionEvidenceService service = new OpinionEvidenceService(new PreTradeContextLoader(
                id -> id.equals(portfolio.id()) ? Optional.of(portfolio) : Optional.empty(),
                id -> Optional.of(benchmark), id -> Optional.of(mandate)), simulation, compliance,
                (portfolioId, orders) -> {
                    forwardedOrders = List.copyOf(orders);
                    return report;
                }, market, catalog);

        private OpinionEvidenceService.Evidence baseline() {
            return collect(List.of(), OpinionWeights.DEFAULT);
        }

        private OpinionEvidenceService.Evidence collect(List<ProposedOrder> orders, OpinionWeights weights) {
            return service.collect(MarketFixture.PORTFOLIO_ID.value(), orders, weights);
        }
    }

    private static final class ScriptedInsights implements MarketInsightQuery {
        private final Map<String, InstrumentNews> news = new LinkedHashMap<>();
        private final Map<String, FundamentalLine> fundamentals = new LinkedHashMap<>();
        private final Map<String, TechnicalLine> technicals = new LinkedHashMap<>();
        private final List<String> requestedInstruments = new ArrayList<>();

        private ScriptedInsights() {
            news.put("ALPHA", OpinionEvidenceServiceTest.news("ALPHA", 2, Freshness.LIVE));
            news.put("BRAVO", OpinionEvidenceServiceTest.news("BRAVO", -2, Freshness.LIVE));
            fundamentals.put("ALPHA", fundamental("ALPHA", "15"));
            fundamentals.put("BRAVO", fundamental("BRAVO", "30"));
            technicals.put("ALPHA", technical("ALPHA", Freshness.LIVE, new TechnicalIndicators(261, 110,
                    110.0, 100.0, 60.0, 0.08, 0.12, TechnicalIndicators.Trend.ABOVE_200_DAY_AVERAGE)));
            technicals.put("BRAVO", technical("BRAVO", Freshness.LIVE, new TechnicalIndicators(261, 90,
                    90.0, 100.0, 40.0, -0.08, -0.12, TechnicalIndicators.Trend.BELOW_200_DAY_AVERAGE)));
        }

        @Override
        public List<InstrumentNews> news(String portfolioId, String instrumentId, int days) {
            requestedInstruments.add(instrumentId);
            return Optional.ofNullable(news.get(instrumentId)).map(List::of).orElseGet(List::of);
        }

        @Override
        public List<FundamentalLine> fundamentals(String portfolioId, String instrumentId) {
            requestedInstruments.add(instrumentId);
            return Optional.ofNullable(fundamentals.get(instrumentId)).map(List::of).orElseGet(List::of);
        }

        @Override
        public List<TechnicalLine> technicals(String portfolioId, String instrumentId) {
            requestedInstruments.add(instrumentId);
            return Optional.ofNullable(technicals.get(instrumentId)).map(List::of).orElseGet(List::of);
        }
    }
}
