package com.amundi.foa.pretrade.infrastructure.view;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.infrastructure.DemoWiring;
import com.amundi.foa.pretrade.infrastructure.view.Views.DriftView;
import com.amundi.foa.pretrade.infrastructure.view.Views.SimulationView;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class PreTradeViewMapperTest {

    private final DemoWiring wiring = new DemoWiring();

    @Test
    void simulation_view_lists_traded_lines_first_with_their_look_through_weight_after_trade() {
        List<OrderRequest> swap = List.of(
                new OrderRequest("SELL", "TotalEnergies", new BigDecimal("5000000"), null),
                new OrderRequest("BUY", "ASML", new BigDecimal("5000000"), null));

        SimulationView view = wiring.views.simulation(wiring.preTrade.simulate("AMUNDI-EUR-ISR", swap));

        DriftView first = view.drift().getFirst();
        assertThat(first.ticker()).isEqualTo("ASML.AS");
        assertThat(first.portfolioAfterPct()).isEqualByComparingTo("12.62");
        assertThat(first.benchmarkPct()).isEqualByComparingTo("9.00");
        assertThat(view.drift()).hasSizeLessThanOrEqualTo(PreTradeViewMapper.MAX_DRIFT_LINES);
        assertThat(view.orders()).extracting(Views.OrderView::name).containsExactly("TotalEnergies", "ASML Holding");
    }
}
