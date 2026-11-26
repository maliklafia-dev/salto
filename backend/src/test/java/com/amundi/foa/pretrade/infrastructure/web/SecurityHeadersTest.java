package com.amundi.foa.pretrade.infrastructure.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import com.amundi.foa.pretrade.infrastructure.config.PreTradeConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;

@WebMvcTest(controllers = PortfolioCatalogController.class)
@Import({PreTradeConfiguration.class, SecurityHeadersFilter.class})
class SecurityHeadersTest {

    @Autowired
    private MockMvc mvc;

    private static ResultMatcher[] hardened() {
        return new ResultMatcher[] {
                header().string("Content-Security-Policy", containsString("default-src 'self'")),
                header().string("Content-Security-Policy", containsString("script-src 'self'")),
                header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")),
                header().string("X-Content-Type-Options", "nosniff"),
                header().string("Referrer-Policy", "no-referrer"),
                header().string("X-Frame-Options", "DENY")};
    }

    @Test
    void api_answers_carry_the_security_headers() throws Exception {
        mvc.perform(get("/api/portfolios")).andExpectAll(hardened());
    }

    @Test
    void error_answers_carry_the_security_headers() throws Exception {
        mvc.perform(get("/api/instruments")).andExpectAll(hardened());
        mvc.perform(get("/api/unknown")).andExpectAll(hardened());
    }

    @Test
    void the_content_security_policy_allows_no_external_host_and_no_inline_script() throws Exception {
        mvc.perform(get("/api/portfolios"))
                .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.not(containsString("http"))))
                .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.not(containsString("unsafe-inline"))))
                .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.not(containsString("unsafe-eval"))));
    }
}
