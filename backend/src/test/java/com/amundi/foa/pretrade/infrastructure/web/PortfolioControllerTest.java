package com.amundi.foa.pretrade.infrastructure.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.amundi.foa.pretrade.infrastructure.config.PreTradeConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = PortfolioController.class)
@Import(PreTradeConfiguration.class)
class PortfolioControllerTest {

    private static final String BASE = "/api/portfolios/AMUNDI-EUR-ISR";

    @Autowired
    private MockMvc mvc;

    @Test
    void overview_returns_the_portfolio_with_its_benchmark() throws Exception {
        mvc.perform(get(BASE + "/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Amundi Actions Europe ISR"))
                .andExpect(jsonPath("$.benchmark").value("Euro Stoxx 50"))
                .andExpect(jsonPath("$.aumEur").value(100000000.00));
    }

    @Test
    void exposure_with_a_value_returns_the_look_through_detail() throws Exception {
        mvc.perform(get(BASE + "/exposure").param("type", "SECTOR").param("value", "ENERGY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exposureType").value("SECTOR"))
                .andExpect(jsonPath("$.totalPct").value(11.85));
    }

    @Test
    void exposure_without_a_value_returns_the_breakdown() throws Exception {
        mvc.perform(get(BASE + "/exposure").param("type", "COUNTRY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weights[0].label").value("FR"));
    }

    @Test
    void compliance_check_returns_the_verdict_per_rule() throws Exception {
        mvc.perform(post(BASE + "/compliance-check").contentType(MediaType.APPLICATION_JSON).content("""
                        {"orders":[{"side":"SELL","instrument":"TotalEnergies","amountEur":5000000},
                                   {"side":"BUY","instrument":"ASML","amountEur":5000000}]}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rules.length()").value(5));
    }

    @Test
    void simulation_and_draft_are_served_for_a_compliant_swap() throws Exception {
        String swap = """
                {"orders":[{"side":"SELL","instrument":"TTE.PA","amountEur":2000000},
                           {"side":"BUY","instrument":"ASML.AS","amountEur":2000000,"limitPrice":640}]}""";
        mvc.perform(post(BASE + "/simulation").contentType(MediaType.APPLICATION_JSON).content(swap))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orders.length()").value(2))
                .andExpect(jsonPath("$.drift[0].ticker").exists());
        mvc.perform(post(BASE + "/order-drafts").contentType(MediaType.APPLICATION_JSON).content(swap))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.destination").value("DEALING_DESK"))
                .andExpect(jsonPath("$.lines[1].orderType").value("LIMIT"));
    }

    @Test
    void invalid_orders_are_rejected_with_a_business_message() throws Exception {
        mvc.perform(post(BASE + "/simulation").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orders\":[{\"side\":\"HOLD\",\"instrument\":\"ASML\",\"amountEur\":1000}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
        mvc.perform(post(BASE + "/simulation").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Malformed request"));
    }

    @Test
    void rejected_draft_and_unknown_portfolio_are_reported() throws Exception {
        mvc.perform(post(BASE + "/order-drafts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orders\":[{\"side\":\"BUY\",\"instrument\":\"Lukoil\",\"amountEur\":1000000}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("SANCTIONS_RUSSIA")));
        mvc.perform(get("/api/portfolios/UNKNOWN/overview"))
                .andExpect(status().isNotFound());
    }

    private static final String TTE_TO_ASML_5M = """
            {"orders":[{"side":"SELL","instrument":"TTE.PA","amountEur":5000000},
                       {"side":"BUY","instrument":"ASML.AS","amountEur":5000000}]}""";

    @Test
    void the_mandate_lists_its_rules_and_editable_limits() throws Exception {
        mvc.perform(get(BASE + "/mandate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rules.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(4)))
                .andExpect(jsonPath("$.rules[?(@.code=='ISSUER_CONCENTRATION')].parameters[0].key").value("issuerLimit"))
                .andExpect(jsonPath("$.rules[?(@.code=='ISSUER_CONCENTRATION')].parameters[0].value").value(10.0));
    }

    @Test
    void the_cockpit_returns_gauges_issuer_headroom_and_sector_deviations() throws Exception {
        mvc.perform(get(BASE + "/cockpit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aumEur").value(100000000.00))
                .andExpect(jsonPath("$.gauges[?(@.code=='ISSUER_CONCENTRATION')].limit").value(10.0))
                .andExpect(jsonPath("$.gauges[?(@.code=='CARBON_INTENSITY')].status").exists())
                .andExpect(jsonPath("$.issuers[0].headroomEur").exists())
                .andExpect(jsonPath("$.sectors[0].activePct").exists());
    }

    @Test
    void the_sandbox_cockpit_uses_the_given_limits_and_refuses_invalid_ones() throws Exception {
        mvc.perform(post(BASE + "/cockpit").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"overrides\":{\"issuerLimit\":12}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gauges[?(@.code=='ISSUER_CONCENTRATION')].limit").value(12.0));
        mvc.perform(post(BASE + "/cockpit").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"overrides\":{\"issuerLimit\":900}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("issuerLimit")));
    }

    @Test
    void the_capacity_endpoint_returns_the_largest_compliant_swap() throws Exception {
        mvc.perform(post(BASE + "/capacity").contentType(MediaType.APPLICATION_JSON).content(TTE_TO_ASML_5M))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REDUCED"))
                .andExpect(jsonPath("$.scalePercent").value(47.6))
                .andExpect(jsonPath("$.requestedStatus").value("REJECTED"))
                .andExpect(jsonPath("$.requestedViolations[0].code").value("ISSUER_CONCENTRATION"))
                .andExpect(jsonPath("$.maximalOrders[0].amountEur").value(2380000.0))
                .andExpect(jsonPath("$.maximalOrders[1].amountEur").value(2380000.0));
    }

    @Test
    void a_compliance_check_with_overrides_answers_for_the_sandbox_only() throws Exception {
        mvc.perform(post(BASE + "/compliance-check").contentType(MediaType.APPLICATION_JSON).content("""
                        {"orders":[{"side":"SELL","instrument":"TTE.PA","amountEur":5000000},
                                   {"side":"BUY","instrument":"ASML.AS","amountEur":5000000}],
                         "overrides":{"issuerLimit":15}}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rules[?(@.code=='ISSUER_CONCENTRATION')].passed").value(true));
    }

    @Test
    void an_order_draft_ignores_overrides_and_stays_bound_to_the_real_mandate() throws Exception {
        mvc.perform(post(BASE + "/order-drafts").contentType(MediaType.APPLICATION_JSON).content("""
                        {"orders":[{"side":"SELL","instrument":"TTE.PA","amountEur":5000000},
                                   {"side":"BUY","instrument":"ASML.AS","amountEur":5000000}],
                         "overrides":{"issuerLimit":15}}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("ISSUER_CONCENTRATION")));
    }

    @Test
    void the_scenarios_endpoint_compares_options_next_to_the_current_portfolio() throws Exception {
        mvc.perform(post(BASE + "/scenarios").contentType(MediaType.APPLICATION_JSON).content("""
                        {"scenarios":[
                          {"name":"Swap 2M","orders":[{"side":"SELL","instrument":"TTE.PA","amountEur":2000000},
                                                      {"side":"BUY","instrument":"ASML.AS","amountEur":2000000}]},
                          {"name":"Swap 5M","orders":[{"side":"SELL","instrument":"TTE.PA","amountEur":5000000},
                                                      {"side":"BUY","instrument":"ASML.AS","amountEur":5000000}]},
                          {"name":"Too big","orders":[{"side":"SELL","instrument":"TTE.PA","amountEur":900000000}]}]}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseline.status").value("APPROVED"))
                .andExpect(jsonPath("$.baseline.turnoverPct").value(0))
                .andExpect(jsonPath("$.scenarios.length()").value(3))
                .andExpect(jsonPath("$.scenarios[0].status").value("APPROVED"))
                .andExpect(jsonPath("$.scenarios[0].turnoverPct").value(2.0))
                .andExpect(jsonPath("$.scenarios[1].status").value("REJECTED"))
                .andExpect(jsonPath("$.scenarios[1].violations[0].code").value("ISSUER_CONCENTRATION"))
                .andExpect(jsonPath("$.scenarios[2].failure").exists());
    }

    @Test
    void too_many_scenarios_are_a_business_error() throws Exception {
        String one = "{\"name\":\"s\",\"orders\":[{\"side\":\"BUY\",\"instrument\":\"ASML\",\"amountEur\":1000000}]}";
        mvc.perform(post(BASE + "/scenarios").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scenarios\":[" + String.join(",", java.util.Collections.nCopies(5, one)) + "]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("4")));
    }
}
