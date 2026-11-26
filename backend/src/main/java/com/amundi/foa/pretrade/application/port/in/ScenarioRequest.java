package com.amundi.foa.pretrade.application.port.in;

import java.util.List;

/**
 * A named set of orders to evaluate next to other scenarios.
 */
public record ScenarioRequest(String name, List<OrderRequest> orders) {
}
