package com.amundi.foa.pretrade.infrastructure.ai;

import com.amundi.foa.pretrade.application.port.in.ScenarioRequest;
import java.util.List;
import org.springframework.ai.tool.annotation.ToolParam;

public record ScenarioInput(
        @ToolParam(description = "Short label of the scenario, e.g. Rotation energie vers tech") String name,
        @ToolParam(description = "Virtual orders of this scenario") List<OrderInput> orders) {

    ScenarioRequest toRequest() {
        return new ScenarioRequest(name, orders == null ? null : orders.stream().map(OrderInput::toRequest).toList());
    }
}
