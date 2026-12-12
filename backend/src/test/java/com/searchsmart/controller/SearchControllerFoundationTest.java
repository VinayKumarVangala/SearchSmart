package com.searchsmart.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SearchControllerFoundationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthAndCatalogSummaryReportOverTenThousandUniqueTerms() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("UP")))
                .andExpect(jsonPath("$.uniqueTermsLoaded", greaterThanOrEqualTo(10000)));

        mockMvc.perform(get("/api/v1/catalog/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uniqueTermCount", greaterThanOrEqualTo(10000)))
                .andExpect(jsonPath("$.syntheticData", is(true)))
                .andExpect(jsonPath("$.ready", is(true)));
    }

    @Test
    void linearSmartAndCompareEndpointsReturnValidPayloads() throws Exception {
        mockMvc.perform(get("/api/v1/search/linear").param("q", "wireless h").param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.engine", is("LINEAR")))
                .andExpect(jsonPath("$.metrics.termsScanned", greaterThanOrEqualTo(10000)));

        mockMvc.perform(get("/api/v1/search/smart").param("q", "wireless h").param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.engine", is("SMART")))
                .andExpect(jsonPath("$.metrics.trieNodesVisited", greaterThanOrEqualTo(1)));

        mockMvc.perform(get("/api/v1/search/compare").param("q", "best laptop").param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linear.engine", is("LINEAR")))
                .andExpect(jsonPath("$.smart.engine", is("SMART")))
                .andExpect(jsonPath("$.comparisonSummary", notNullValue()));
    }

    @Test
    void rejectsInvalidLimitAndSupportsMetricsReset() throws Exception {
        mockMvc.perform(get("/api/v1/search/linear").param("q", "lap").param("limit", "99"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/metrics/reset"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reset", is(true)));

        mockMvc.perform(get("/api/v1/metrics/snapshot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linear.totalRequests", is(0)));
    }
}
