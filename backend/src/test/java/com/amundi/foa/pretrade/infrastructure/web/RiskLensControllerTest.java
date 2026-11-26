package com.amundi.foa.pretrade.infrastructure.web;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.amundi.foa.pretrade.application.port.in.RiskLensQuery;
import com.amundi.foa.pretrade.application.port.in.RiskLensReport;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = RiskLensController.class)
class RiskLensControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RiskLensQuery riskLens;

    @Test
    void the_risk_lens_endpoint_returns_the_report_for_the_orders() throws Exception {
        when(riskLens.riskLens(eq("AMUNDI-EUR-ISR"), anyList())).thenReturn(new RiskLensReport("AMUNDI-EUR-ISR",
                RiskLensReport.Status.INSUFFICIENT_DATA, 12, null, null, List.of(), List.of()));

        mvc.perform(post("/api/portfolios/AMUNDI-EUR-ISR/risk-lens").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orders\":[{\"side\":\"SELL\",\"instrument\":\"TotalEnergies\",\"amountEur\":5000000}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INSUFFICIENT_DATA"))
                .andExpect(jsonPath("$.observations").value(12));
    }
}
