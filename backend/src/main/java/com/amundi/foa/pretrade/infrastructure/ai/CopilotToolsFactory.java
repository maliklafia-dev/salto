package com.amundi.foa.pretrade.infrastructure.ai;

import com.amundi.foa.pretrade.application.port.in.CheckPreTradeComplianceUseCase;
import com.amundi.foa.pretrade.application.port.in.LookThroughExposureQuery;
import com.amundi.foa.pretrade.application.port.in.PortfolioOverviewQuery;
import com.amundi.foa.pretrade.application.port.in.CompareScenariosUseCase;
import com.amundi.foa.pretrade.application.port.in.FindMaxCompliantSizeUseCase;
import com.amundi.foa.pretrade.application.port.in.MandateCockpitQuery;
import com.amundi.foa.pretrade.application.port.in.PrepareOrderDraftUseCase;
import com.amundi.foa.pretrade.application.port.in.SimulatePortfolioImpactUseCase;
import com.amundi.foa.pretrade.infrastructure.view.PreTradeViewMapper;
import org.springframework.stereotype.Component;

@Component
public class CopilotToolsFactory {

    private final PortfolioOverviewQuery overviewQuery;
    private final LookThroughExposureQuery exposureQuery;
    private final SimulatePortfolioImpactUseCase simulation;
    private final CheckPreTradeComplianceUseCase compliance;
    private final PrepareOrderDraftUseCase drafts;
    private final MandateCockpitQuery cockpit;
    private final FindMaxCompliantSizeUseCase capacity;
    private final CompareScenariosUseCase scenarios;
    private final PreTradeViewMapper views;

    public CopilotToolsFactory(PortfolioOverviewQuery overviewQuery, LookThroughExposureQuery exposureQuery,
                               SimulatePortfolioImpactUseCase simulation, CheckPreTradeComplianceUseCase compliance,
                               PrepareOrderDraftUseCase drafts, MandateCockpitQuery cockpit,
                               FindMaxCompliantSizeUseCase capacity, CompareScenariosUseCase scenarios,
                               PreTradeViewMapper views) {
        this.overviewQuery = overviewQuery;
        this.exposureQuery = exposureQuery;
        this.simulation = simulation;
        this.compliance = compliance;
        this.drafts = drafts;
        this.cockpit = cockpit;
        this.capacity = capacity;
        this.scenarios = scenarios;
        this.views = views;
    }

    public CopilotTools create(WidgetCollector widgets) {
        return new CopilotTools(overviewQuery, exposureQuery, simulation, compliance, drafts, cockpit, capacity, scenarios, views, widgets);
    }
}
