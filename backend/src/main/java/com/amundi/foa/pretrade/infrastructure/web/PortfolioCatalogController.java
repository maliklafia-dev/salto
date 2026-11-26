package com.amundi.foa.pretrade.infrastructure.web;

import com.amundi.foa.pretrade.application.port.in.InstrumentSearchQuery;
import com.amundi.foa.pretrade.application.port.in.PortfolioCatalogQuery;
import com.amundi.foa.pretrade.infrastructure.view.PreTradeViewMapper;
import com.amundi.foa.pretrade.infrastructure.view.Views.InstrumentView;
import com.amundi.foa.pretrade.infrastructure.view.Views.PortfolioSummaryView;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Funds the manager can work on and instrument lookup for the order entry.
 */
@RestController
@RequestMapping("/api")
public class PortfolioCatalogController {

    private final PortfolioCatalogQuery portfolios;
    private final InstrumentSearchQuery instruments;
    private final PreTradeViewMapper views;

    public PortfolioCatalogController(PortfolioCatalogQuery portfolios, InstrumentSearchQuery instruments,
                                      PreTradeViewMapper views) {
        this.portfolios = portfolios;
        this.instruments = instruments;
        this.views = views;
    }

    @GetMapping("/portfolios")
    public List<PortfolioSummaryView> portfolios() {
        return portfolios.portfolios().stream().map(views::summary).toList();
    }

    @GetMapping("/instruments")
    public List<InstrumentView> instruments(@RequestParam("q") String text) {
        return instruments.search(text).stream().map(views::instrument).toList();
    }
}
