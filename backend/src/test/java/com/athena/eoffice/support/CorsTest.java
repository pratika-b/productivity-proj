package com.athena.eoffice.support;

import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Browser preflight to an authenticated endpoint must succeed without a token (regression: it returned 401). */
class CorsTest extends IntegrationTest {
    @Test
    void preflightToAnAuthenticatedEndpointIsAnswered() throws Exception {
        mvc.perform(options("/productivity/scores").header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET").header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }
}
