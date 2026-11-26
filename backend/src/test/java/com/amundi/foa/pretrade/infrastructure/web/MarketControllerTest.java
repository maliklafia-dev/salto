package com.amundi.foa.pretrade.infrastructure.web;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.amundi.foa.pretrade.application.market.ProviderStatus;
import com.amundi.foa.pretrade.application.market.QuoteBoardRefresher;
import com.amundi.foa.pretrade.application.port.in.MarketDataQuery;
import com.amundi.foa.pretrade.domain.market.Freshness;
import com.amundi.foa.pretrade.domain.market.MarketEvent.QuoteBoard;
import com.amundi.foa.pretrade.domain.market.MarketEvent.QuoteLine;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = MarketController.class)
class MarketControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private MarketDataQuery market;

    @MockitoBean
    private QuoteBoardRefresher boards;

    @MockitoBean
    private MarketStreamHub hub;

    @Test
    void the_quote_board_of_a_fund_lists_price_provider_and_freshness() throws Exception {
        when(boards.board("AMUNDI-EUR-ISR")).thenReturn(new QuoteBoard("AMUNDI-EUR-ISR", Instant.parse("2026-11-02T10:00:00Z"),
                List.of(new QuoteLine("ASML.AS", "ASML Holding", new BigDecimal("701.4"), "EUR", "yahoo", Freshness.LIVE,
                        Instant.parse("2026-11-02T09:59:00Z"), null))));

        mvc.perform(get("/api/market/quotes").param("portfolioId", "AMUNDI-EUR-ISR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].provider").value("yahoo"))
                .andExpect(jsonPath("$.lines[0].freshness").value("LIVE"));
    }

    @Test
    void the_provider_status_says_whether_a_provider_is_configured_without_exposing_keys() throws Exception {
        when(market.providers()).thenReturn(List.of(new ProviderStatus("finnhub", true, false, "NOT_CONFIGURED", null),
                new ProviderStatus("demo", false, true, "OK", Instant.parse("2026-11-02T10:00:00Z"))));

        mvc.perform(get("/api/market/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].configured").value(false))
                .andExpect(content().string(not(containsString("Token"))));
    }

    @Test
    void the_number_of_days_and_identifiers_are_validated() throws Exception {
        mvc.perform(get("/api/market/history").param("instrument", "../../etc").param("days", "30"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/market/history").param("instrument", "ASML.AS").param("days", "100000"))
                .andExpect(status().isBadRequest());
    }
}
