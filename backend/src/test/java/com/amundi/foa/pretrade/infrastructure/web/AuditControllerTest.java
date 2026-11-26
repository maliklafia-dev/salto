package com.amundi.foa.pretrade.infrastructure.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.amundi.foa.pretrade.application.service.AuditTrail;
import com.amundi.foa.pretrade.domain.audit.AuditAction;
import com.amundi.foa.pretrade.infrastructure.config.AuditConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = AuditController.class, properties = {
        "copilot.audit.url=jdbc:h2:mem:audit-controller-test;DB_CLOSE_DELAY=-1"})
@Import(AuditConfiguration.class)
class AuditControllerTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private AuditTrail trail;

    @BeforeEach
    void seed() {
        trail.record(AuditAction.SIMULATION, "FUND-1", "SIMULATED", false, "Simulated 1 order", "BUY Alpha 100");
        trail.record(AuditAction.COMPLIANCE_CHECK, "FUND-2", "REJECTED", true, "=HYPERLINK(\"http://x\")", "");
    }

    @Test
    void the_journal_lists_entries_with_status_and_integrity() throws Exception {
        mvc.perform(get("/api/audit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status.enabled").value(true))
                .andExpect(jsonPath("$.status.storage").value("h2"))
                .andExpect(jsonPath("$.integrity.valid").value(true))
                .andExpect(jsonPath("$.entries[0].action").value("COMPLIANCE_CHECK"))
                .andExpect(jsonPath("$.entries[0].sandbox").value(true))
                .andExpect(jsonPath("$.entries[0].portfolioId").value("FUND-2"));
    }

    @Test
    void the_journal_can_be_filtered_by_fund_and_action() throws Exception {
        mvc.perform(get("/api/audit").param("portfolioId", "FUND-1").param("action", "SIMULATION").param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries.length()").value(1))
                .andExpect(jsonPath("$.entries[0].summary").value("Simulated 1 order"));
    }

    @Test
    void an_unknown_action_or_an_oversized_page_is_rejected() throws Exception {
        mvc.perform(get("/api/audit").param("action", "DELETE_EVERYTHING")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/audit").param("limit", "0")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/audit").param("limit", "5001")).andExpect(status().isBadRequest());
    }

    @Test
    void a_page_size_that_is_not_a_number_is_a_business_error_and_action_names_ignore_case() throws Exception {
        mvc.perform(get("/api/audit").param("limit", "many")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/audit").param("action", "simulation")).andExpect(status().isOk());
    }

    @Test
    void the_csv_export_is_a_download_with_the_integrity_status_and_neutralised_formulas() throws Exception {
        mvc.perform(get("/api/audit/export").param("format", "csv"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", startsWith("attachment; filename=\"audit-journal")))
                .andExpect(header().string("X-Audit-Integrity", "valid"))
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string(startsWith("time,action,portfolio,verdict,sandbox,summary,detail,hash")))
                .andExpect(content().string(containsString("'=HYPERLINK")));
    }

    @Test
    void the_json_export_is_a_download_with_the_same_shape_as_the_journal() throws Exception {
        mvc.perform(get("/api/audit/export").param("format", "json").param("limit", "2"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", startsWith("attachment; filename=\"audit-journal")))
                .andExpect(jsonPath("$.integrity.valid").value(true))
                .andExpect(jsonPath("$.entries.length()").value(2))
                .andExpect(jsonPath("$.entries[0].action").value("COMPLIANCE_CHECK"))
                .andExpect(jsonPath("$.entries[1].action").value("SIMULATION"));
    }

    @Test
    void an_unknown_export_format_is_rejected() throws Exception {
        mvc.perform(get("/api/audit/export").param("format", "xml")).andExpect(status().isBadRequest());
    }
}
