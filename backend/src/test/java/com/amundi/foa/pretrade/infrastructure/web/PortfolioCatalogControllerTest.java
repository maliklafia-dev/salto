package com.amundi.foa.pretrade.infrastructure.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.amundi.foa.pretrade.infrastructure.config.PreTradeConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {PortfolioCatalogController.class, PortfolioController.class})
@Import(PreTradeConfiguration.class)
class PortfolioCatalogControllerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void the_portfolio_list_returns_the_three_funds_with_benchmark_mandate_and_assets() throws Exception {
        mvc.perform(get("/api/portfolios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value("AMUNDI-EUR-ISR"))
                .andExpect(jsonPath("$[?(@.id=='AMUNDI-WLD-CLIMATE')].benchmark").value("MSCI World (demo subset)"))
                .andExpect(jsonPath("$[0].aumEur").value(100000000.00))
                .andExpect(jsonPath("$[0].mandate").exists());
    }

    @Test
    void instrument_search_returns_matches_and_refuses_blank_or_oversized_text() throws Exception {
        mvc.perform(get("/api/instruments").param("q", "asml"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ticker").value("ASML.AS"))
                .andExpect(jsonPath("$[0].sector").value("INFORMATION_TECHNOLOGY"));
        mvc.perform(get("/api/instruments").param("q", " ")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/instruments").param("q", "x".repeat(51))).andExpect(status().isBadRequest());
    }

    @Test
    void every_fund_serves_its_overview_with_benchmark_sectors_and_its_cockpit() throws Exception {
        for (String id : new String[] {"AMUNDI-EUR-ISR", "AMUNDI-EUR-CORE", "AMUNDI-WLD-CLIMATE"}) {
            mvc.perform(get("/api/portfolios/" + id + "/overview"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.benchmarkSectors.length()").value(org.hamcrest.Matchers.greaterThan(5)));
            mvc.perform(get("/api/portfolios/" + id + "/cockpit"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.gauges.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(3)));
        }
    }
}
