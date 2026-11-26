package com.amundi.foa.pretrade.infrastructure.ai;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.NotFoundException;
import com.amundi.foa.pretrade.application.copilot.AgentId;
import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.application.port.in.RiskLensQuery;
import com.amundi.foa.pretrade.domain.model.DomainException;
import com.amundi.foa.pretrade.infrastructure.view.Views.ErrorView;
import java.util.List;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

public class RiskTools {

    private final RiskLensQuery riskLens;
    private final WidgetCollector widgets;

    RiskTools(RiskLensQuery riskLens, WidgetCollector widgets) {
        this.riskLens = riskLens;
        this.widgets = widgets;
    }

    public static ToolSet toolSet(RiskLensQuery riskLens) {
        return new ToolSet(AgentId.QUANT_RISK, RiskTools.class, widgets -> new RiskTools(riskLens, widgets));
    }

    @Tool(name = "get_risk_lens", description = """
            Computes the market risk of a fund from one year of daily prices, before and after optional virtual orders: \
            annualised volatility, historical VaR and CVaR at 95 and 99 percent (1 day), parametric VaR (1 and 10 days), \
            beta against the benchmark, maximum drawdown, stress results (rates up 100 bp, oil up 30 percent, equities down \
            20 percent, European energy shock; change in value, negative for a loss), correlations of the largest holdings, \
            the provider and freshness of every price series and the overall data quality (LIVE, MIXED or DEMO; MIXED \
            figures combine real and demo prices and are indicative only). Figures are fractions (0.0123 means 1.23 \
            percent). Returns INSUFFICIENT_DATA below 60 common observations.""")
    public Object getRiskLens(
            @ToolParam(description = "Portfolio identifier, e.g. AMUNDI-EUR-ISR") String portfolioId,
            @ToolParam(description = "Optional virtual orders to evaluate", required = false) List<OrderInput> proposedOrders) {
        try {
            List<OrderRequest> orders = proposedOrders == null ? List.of() : proposedOrders.stream().map(OrderInput::toRequest).toList();
            Object report = riskLens.riskLens(portfolioId, orders);
            widgets.add("riskLens", report);
            return report;
        } catch (InvalidRequestException | NotFoundException | DomainException exception) {
            ErrorView error = new ErrorView(exception.getMessage());
            widgets.add("error", error);
            return error;
        }
    }
}
