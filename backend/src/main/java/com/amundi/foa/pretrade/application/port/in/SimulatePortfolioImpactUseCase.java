package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.domain.simulation.SimulationResult;
import java.util.List;

public interface SimulatePortfolioImpactUseCase {

    SimulationResult simulate(String portfolioId, List<OrderRequest> orders);
}
