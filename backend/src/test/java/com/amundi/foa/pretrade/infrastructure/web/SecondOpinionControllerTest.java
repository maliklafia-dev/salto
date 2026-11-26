package com.amundi.foa.pretrade.infrastructure.web;

import com.amundi.foa.pretrade.domain.audit.AuditAction;
import com.amundi.foa.pretrade.domain.audit.AuditEntry;
import com.amundi.foa.pretrade.domain.audit.AuditFilter;
import com.amundi.foa.pretrade.domain.port.AuditLog;
import com.amundi.foa.pretrade.infrastructure.PreTradeCopilotApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.InflaterInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = PreTradeCopilotApplication.class, properties = {
        "market.live-enabled=false", "spring.ai.anthropic.api-key=not-configured",
        "spring.ai.mcp.server.enabled=false", "copilot.audit.url=jdbc:h2:mem:opinion-http-tests;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class SecondOpinionControllerTest {

    private static final String ENDPOINT = "/api/portfolios/AMUNDI-EUR-ISR/second-opinion";
    private static final String COMPLIANT_CAUTION_REQUEST = """
            {"orders":[{"side":"SELL","instrument":"TotalEnergies","amountEur":2000000},
                       {"side":"BUY","instrument":"ASML.AS","amountEur":2000000}],
             "thresholds":{"favorableMin":100,"unfavorableMax":99}}
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private AuditLog audit;

    @Test
    void public_order_json_and_nested_weights_are_applied() throws Exception {
        mvc.perform(post(ENDPOINT).contentType(MediaType.APPLICATION_JSON).content("""
                {"orders":[{"side":"SELL","instrument":"TotalEnergies","amountEur":1000000}],
                 "weights":{"quantRisk":50,"news":20,"fundamentals":20,"technicals":10},"mode":"DEEP"}
                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weights.quantRisk").value(50))
                .andExpect(jsonPath("$.weights.news").value(20))
                .andExpect(jsonPath("$.trace.mode").value("DEEP"));
    }

    @Test
    void an_unknown_mode_is_rejected_instead_of_silently_running_fast() throws Exception {
        mvc.perform(post(ENDPOINT).contentType(MediaType.APPLICATION_JSON).content("{\"mode\":\"UNKNOWN\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void incomplete_weights_are_rejected_instead_of_replaced_with_defaults() throws Exception {
        mvc.perform(post(ENDPOINT).contentType(MediaType.APPLICATION_JSON).content("{\"weights\":{\"quantRisk\":50}}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void incomplete_thresholds_are_rejected_instead_of_replaced_with_defaults() throws Exception {
        mvc.perform(post(ENDPOINT).contentType(MediaType.APPLICATION_JSON).content("{\"thresholds\":{\"favorableMin\":70}}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalid_weights_return_a_client_error_without_a_server_error() throws Exception {
        mvc.perform(post(ENDPOINT).contentType(MediaType.APPLICATION_JSON).content("""
                {"weights":{"quantRisk":-10,"news":50,"fundamentals":40,"technicals":20}}
                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void a_client_hash_cannot_create_a_divergence_without_a_server_opinion() throws Exception {
        int before = decisions();
        mvc.perform(post(ENDPOINT + "/divergence").contentType(MediaType.APPLICATION_JSON).content("""
                {"managerId":"PM-ALICE","proceed":true,"justification":"Documented investment committee decision",
                 "opinionInputHash":"forged-hash","modelId":"forged-model","promptVersion":"forged-prompt"}
                """))
                .andExpect(status().isBadRequest());
        assertThat(decisions()).isEqualTo(before);
    }

    @Test
    void an_unknown_opinion_reference_cannot_create_a_divergence() throws Exception {
        int before = decisions();
        mvc.perform(post(ENDPOINT + "/divergence").contentType(MediaType.APPLICATION_JSON).content("""
                {"opinionId":"00000000-0000-0000-0000-000000000000","managerId":"PM-ALICE",
                 "proceed":true,"justification":"Documented investment committee decision"}
                """))
                .andExpect(status().isBadRequest());
        assertThat(decisions()).isEqualTo(before);
    }

    @Test
    void a_divergence_records_server_provenance_and_keeps_the_audit_chain_valid() throws Exception {
        JsonNode opinion = evaluate(COMPLIANT_CAUTION_REQUEST);
        assertThat(opinion.path("complianceStatus").asText()).isEqualTo("APPROVED");
        assertThat(opinion.path("signal").asText()).isEqualTo("UNFAVORABLE");
        assertThat(opinion.path("divergence").asBoolean()).isTrue();
        String justification = "Committee accepts the documented market risk for the approved scenario";

        mvc.perform(post(ENDPOINT + "/divergence").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("opinionId", opinion.path("opinionId").asText(),
                                "managerId", "PM-ALICE", "proceed", true, "justification", justification))))
                .andExpect(status().isCreated());

        AuditEntry entry = audit.recent(AuditFilter.of("AMUNDI-EUR-ISR", AuditAction.DIVERGENCE_DECISION, 1)).get(0);
        assertThat(entry.summary()).contains(justification);
        assertThat(entry.detail()).contains(opinion.path("inputHash").asText(), "PM-ALICE");
        assertThat(auditSources(entry.detail())).contains("4:demo4:DEMO");
        assertThat(audit.verify().valid()).isTrue();
    }

    @Test
    void an_opinion_cannot_be_reused_for_another_portfolio() throws Exception {
        JsonNode opinion = evaluate(COMPLIANT_CAUTION_REQUEST);
        int before = decisions();
        mvc.perform(post("/api/portfolios/AMUNDI-EUR-CORE/second-opinion/divergence")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of(
                                "opinionId", opinion.path("opinionId").asText(), "managerId", "PM-ALICE",
                                "proceed", false, "justification", "Review completed"))))
                .andExpect(status().isBadRequest());
        assertThat(decisions()).isEqualTo(before);
    }

    @Test
    void oversized_justifications_are_rejected_without_truncated_audit_entries() throws Exception {
        JsonNode opinion = evaluate(COMPLIANT_CAUTION_REQUEST);
        int before = decisions();
        mvc.perform(post(ENDPOINT + "/divergence").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("opinionId", opinion.path("opinionId").asText(), "managerId", "PM-ALICE",
                                "proceed", true, "justification", "x".repeat(3000)))))
                .andExpect(status().isBadRequest());
        assertThat(decisions()).isEqualTo(before);
    }

    @Test
    void an_aligned_compliance_and_opinion_result_cannot_be_recorded_as_a_divergence() throws Exception {
        JsonNode opinion = evaluate(COMPLIANT_CAUTION_REQUEST.replace("\"favorableMin\":100,\"unfavorableMax\":99",
                "\"favorableMin\":1,\"unfavorableMax\":0"));
        assertThat(opinion.path("complianceStatus").asText()).isEqualTo("APPROVED");
        assertThat(opinion.path("signal").asText()).isEqualTo("FAVORABLE");
        assertThat(opinion.path("divergence").asBoolean()).isFalse();
        int before = decisions();
        mvc.perform(post(ENDPOINT + "/divergence").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("opinionId", opinion.path("opinionId").asText(),
                                "managerId", "PM-ALICE", "proceed", true, "justification", "Reviewed"))))
                .andExpect(status().isBadRequest());
        assertThat(decisions()).isEqualTo(before);
    }

    private JsonNode evaluate(String body) throws Exception {
        return json.readTree(mvc.perform(post(ENDPOINT).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private int decisions() {
        return audit.recent(AuditFilter.of(null, AuditAction.DIVERGENCE_DECISION, 100)).size();
    }

    private static String auditSources(String detail) throws Exception {
        Map<String, String> fields = new LinkedHashMap<>();
        int offset = 0;
        while (offset < detail.length()) {
            int keySeparator = detail.indexOf(':', offset);
            assertThat(keySeparator).isGreaterThanOrEqualTo(offset);
            int keyLength = Integer.parseInt(detail.substring(offset, keySeparator));
            assertThat(keyLength).isGreaterThan(0);
            int keyStart = keySeparator + 1;
            int keyEnd = keyStart + keyLength;
            assertThat(keyEnd).isLessThan(detail.length());
            assertThat(detail.charAt(keyEnd)).isEqualTo('=');
            int valueSeparator = detail.indexOf(':', keyEnd + 1);
            assertThat(valueSeparator).isGreaterThan(keyEnd);
            int valueLength = Integer.parseInt(detail.substring(keyEnd + 1, valueSeparator));
            assertThat(valueLength).isGreaterThanOrEqualTo(0);
            int valueStart = valueSeparator + 1;
            int valueEnd = valueStart + valueLength;
            assertThat(valueEnd).isLessThan(detail.length());
            assertThat(detail.charAt(valueEnd)).isEqualTo('\n');
            assertThat(fields.put(detail.substring(keyStart, keyEnd), detail.substring(valueStart, valueEnd))).isNull();
            offset = valueEnd + 1;
        }
        String encoding = fields.get("sourceEncoding");
        assertThat(encoding).isIn("groups-v2(provider,freshness,epochSecond,nanos+instrumentIds)",
                "deflate-base64(groups-v2)");
        String sources = fields.get("sources");
        assertThat(sources).isNotNull();
        if ("deflate-base64(groups-v2)".equals(encoding)) {
            try (InflaterInputStream input = new InflaterInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(sources)))) {
                return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(input.readAllBytes())).toString();
            }
        }
        return sources;
    }
}
