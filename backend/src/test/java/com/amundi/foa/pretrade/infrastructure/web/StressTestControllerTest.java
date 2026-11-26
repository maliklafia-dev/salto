package com.amundi.foa.pretrade.infrastructure.web;

import com.amundi.foa.pretrade.infrastructure.PreTradeCopilotApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = PreTradeCopilotApplication.class, properties = {
        "market.live-enabled=false", "spring.ai.anthropic.api-key=not-configured",
        "spring.ai.mcp.server.enabled=false", "copilot.audit.url=jdbc:h2:mem:stress-http-tests;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class StressTestControllerTest {

    private static final String PORTFOLIO = "/api/portfolios/AMUNDI-EUR-ISR";
    private static final String ENDPOINT = PORTFOLIO + "/stress-test";
    private static final String SALE = """
            [{"side":"SELL","instrument":"TotalEnergies","amountEur":2000000}]
            """;
    private static final String SWAP = """
            [{"side":"SELL","instrument":"TotalEnergies","amountEur":2000000},
             {"side":"BUY","instrument":"ASML.AS","amountEur":2000000}]
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Test
    void baseline_equity_stress_includes_fund_look_through_but_not_cash() throws Exception {
        mvc.perform(post(ENDPOINT).contentType(MediaType.APPLICATION_JSON)
                        .content(request("[]", "EQUITIES_DOWN_20PCT", "1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.portfolioId").value("AMUNDI-EUR-ISR"))
                .andExpect(jsonPath("$.scenario").value("EQUITIES_DOWN_20PCT"))
                .andExpect(jsonPath("$.scale").value(1.0))
                .andExpect(jsonPath("$.beforeReturnFraction").value(-0.192))
                .andExpect(jsonPath("$.afterReturnFraction").value(-0.192))
                .andExpect(jsonPath("$.beforePnlEur").value(-19200000.0))
                .andExpect(jsonPath("$.afterPnlEur").value(-19200000.0));
    }

    @ParameterizedTest
    @CsvSource({"0, 0, 0, 0, 0", "1, -0.192, -0.188, -19200000, -18800000",
            "2, -0.384, -0.376, -38400000, -37600000"})
    void selling_to_cash_reduces_the_stress_at_each_supported_intensity(
            String scale, double beforeReturn, double afterReturn, double beforePnl, double afterPnl) throws Exception {
        mvc.perform(post(ENDPOINT).contentType(MediaType.APPLICATION_JSON)
                        .content(request(SALE, "EQUITIES_DOWN_20PCT", scale)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.beforeReturnFraction").value(beforeReturn))
                .andExpect(jsonPath("$.afterReturnFraction").value(afterReturn))
                .andExpect(jsonPath("$.beforePnlEur").value(beforePnl))
                .andExpect(jsonPath("$.afterPnlEur").value(afterPnl));
    }

    @Test
    void sector_reallocation_changes_the_named_shock_without_mutating_the_portfolio() throws Exception {
        JsonNode original = overview();
        // The demo's sector weights yield 49,100 EUR; moving 2 M EUR from +12% energy to -1% technology loses 260,000 EUR.
        mvc.perform(post(ENDPOINT).contentType(MediaType.APPLICATION_JSON)
                        .content(request(SWAP, "OIL_UP_30PCT", "1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.beforeReturnFraction").value(0.000491))
                .andExpect(jsonPath("$.afterReturnFraction").value(-0.002109))
                .andExpect(jsonPath("$.beforePnlEur").value(49100.0))
                .andExpect(jsonPath("$.afterPnlEur").value(-210900.0));
        assertThat(overview()).isEqualTo(original);
        mvc.perform(post(ENDPOINT).contentType(MediaType.APPLICATION_JSON)
                        .content(request("[]", "OIL_UP_30PCT", "1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.afterPnlEur").value(49100.0));
    }

    @Test
    void eur_amounts_are_rounded_from_the_unrounded_return() throws Exception {
        mvc.perform(post(ENDPOINT).contentType(MediaType.APPLICATION_JSON)
                        .content(request("[]", "EQUITIES_DOWN_20PCT", "0.333333")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.beforeReturnFraction").value(-0.064))
                .andExpect(jsonPath("$.afterReturnFraction").value(-0.064))
                .andExpect(jsonPath("$.beforePnlEur").value(-6399993.60))
                .andExpect(jsonPath("$.afterPnlEur").value(-6399993.60));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "2.01", "null", "\"NaN\"", "\"Infinity\"", "1e309"})
    void invalid_or_non_finite_intensity_is_rejected(String scale) throws Exception {
        mvc.perform(post(ENDPOINT).contentType(MediaType.APPLICATION_JSON)
                        .content(request("[]", "EQUITIES_DOWN_20PCT", scale)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void missing_intensity_is_not_silently_replaced_with_a_default() throws Exception {
        mvc.perform(post(ENDPOINT).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orders\":[],\"scenario\":\"EQUITIES_DOWN_20PCT\"}"))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"UNKNOWN\"", "null", "\"\""})
    void unknown_or_missing_scenario_is_rejected(String scenario) throws Exception {
        mvc.perform(post(ENDPOINT).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orders\":[],\"scenario\":" + scenario + ",\"scale\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void excessive_order_lists_are_rejected_before_simulation() throws Exception {
        String orders = "[" + String.join(",", Collections.nCopies(21,
                "{\"side\":\"SELL\",\"instrument\":\"TotalEnergies\",\"amountEur\":1}")) + "]";
        mvc.perform(post(ENDPOINT).contentType(MediaType.APPLICATION_JSON)
                        .content(request(orders, "EQUITIES_DOWN_20PCT", "1")))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"side\":\"HOLD\",\"instrument\":\"TotalEnergies\",\"amountEur\":100}",
            "{\"side\":\"SELL\",\"instrument\":\"unknown-instrument\",\"amountEur\":100}",
            "{\"side\":\"SELL\",\"instrument\":\"TotalEnergies\",\"amountEur\":-1}",
            "{\"side\":\"SELL\",\"instrument\":\"TotalEnergies\",\"amountEur\":8000000}",
            "{\"side\":\"BUY\",\"instrument\":\"ASML.AS\",\"amountEur\":5000000}"})
    void invalid_or_unfunded_orders_do_not_produce_a_stress_result(String order) throws Exception {
        mvc.perform(post(ENDPOINT).contentType(MediaType.APPLICATION_JSON)
                        .content(request("[" + order + "]", "EQUITIES_DOWN_20PCT", "1")))
                .andExpect(status().isBadRequest());
    }

    private JsonNode overview() throws Exception {
        return json.readTree(mvc.perform(get(PORTFOLIO + "/overview")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private static String request(String orders, String scenario, String scale) {
        return "{\"orders\":" + orders + ",\"scenario\":\"" + scenario + "\",\"scale\":" + scale + "}";
    }
}
