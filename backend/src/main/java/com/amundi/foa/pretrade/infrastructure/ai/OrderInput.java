package com.amundi.foa.pretrade.infrastructure.ai;

import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import java.math.BigDecimal;
import org.springframework.ai.tool.annotation.ToolParam;

public record OrderInput(
        @ToolParam(description = "BUY or SELL") String side,
        @ToolParam(description = "Ticker (e.g. TTE.PA), company name (e.g. TotalEnergies) or fund name") String instrument,
        @ToolParam(description = "Order amount in EUR, e.g. 5000000 for 5 million euros") BigDecimal amountEur,
        @ToolParam(description = "Optional limit price in EUR per share", required = false) BigDecimal limitPrice) {

    OrderRequest toRequest() {
        return new OrderRequest(side, instrument, amountEur, limitPrice);
    }
}
