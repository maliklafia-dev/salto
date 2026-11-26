package com.amundi.foa.pretrade.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.copilot.AgentId;
import com.amundi.foa.pretrade.application.copilot.CapabilityCall;
import com.amundi.foa.pretrade.application.copilot.CapabilityDescriptor;
import com.amundi.foa.pretrade.application.copilot.CopilotWidget;
import com.amundi.foa.pretrade.application.port.in.MarketInsightQuery;
import com.amundi.foa.pretrade.domain.market.Freshness;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MarketToolsTest {

    private final MarketInsightQuery insights = new MarketInsightQuery() {
        @Override
        public List<InstrumentNews> news(String portfolioId, String instrumentId, int days) {
            return List.of(new InstrumentNews("TTE.PA", "TotalEnergies", "gdelt", Freshness.LIVE, Instant.EPOCH, List.of()));
        }

        @Override
        public List<FundamentalLine> fundamentals(String portfolioId, String instrumentId) {
            return List.of(new FundamentalLine("ASML.AS", "ASML", "INFORMATION_TECHNOLOGY", "demo", Freshness.DEMO, Instant.EPOCH,
                    Map.of(), Map.of(), 4));
        }

        @Override
        public List<TechnicalLine> technicals(String portfolioId, String instrumentId) {
            return List.of();
        }
    };
    private final CopilotCapabilities capabilities = new CopilotCapabilities(MarketTools.toolSets(insights));

    @Test
    void each_market_agent_owns_exactly_its_own_tool() {
        assertThat(capabilities.registry().ownedBy(AgentId.MARKET_CONTEXT)).extracting(CapabilityDescriptor::id)
                .containsExactly("get_news");
        assertThat(capabilities.registry().ownedBy(AgentId.FUNDAMENTAL)).extracting(CapabilityDescriptor::id)
                .containsExactly("get_fundamentals");
        assertThat(capabilities.registry().ownedBy(AgentId.TECHNICAL)).extracting(CapabilityDescriptor::id)
                .containsExactly("get_technical_indicators");
    }

    @Test
    void tool_results_carry_provider_and_freshness() {
        ToolCallbackCapabilityExecutor executor = new ToolCallbackCapabilityExecutor(capabilities);

        List<CopilotWidget> news = executor.execute(new CapabilityCall("get_news", "{\"days\":7}"), "AMUNDI-EUR-ISR");
        List<CopilotWidget> fundamentals = executor.execute(new CapabilityCall("get_fundamentals", "{}"), "AMUNDI-EUR-ISR");

        assertThat(news).singleElement().satisfies(widget -> assertThat(widget.type()).isEqualTo("news"));
        assertThat(fundamentals).singleElement().satisfies(widget -> {
            assertThat(widget.type()).isEqualTo("fundamentals");
            assertThat(((List<?>) widget.data())).singleElement()
                    .satisfies(line -> assertThat(((MarketInsightQuery.FundamentalLine) line).freshness()).isEqualTo(Freshness.DEMO));
        });
    }
}
