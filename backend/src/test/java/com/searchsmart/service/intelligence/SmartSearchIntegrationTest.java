package com.searchsmart.service.intelligence;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.searchsmart.dto.SearchRequest;
import com.searchsmart.dto.SearchResponse;
import com.searchsmart.dto.SelectionRequest;
import com.searchsmart.engine.SmartSearchEngine;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SmartSearchIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SmartSearchEngine smartSearchEngine;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SmartSearchIntelligenceImpl intelligence;

    @Autowired
    private UserProfileService userProfiles;

    @Test
    void skipsCachingWhenProfileChangesAfterLookup() {
        SearchRequest request = new SearchRequest("wireless h", 5, "cache-race-user", "cache-race", true);
        SearchResponse previous = smartSearchEngine.search(request);
        int productId = previous.suggestions().getFirst().productId();
        int termId = previous.suggestions().getFirst().termId();
        userProfiles.recordSelection(request.userId(), termId, productId, null, null);

        assertThat(intelligence.lookupCache(request, "wireless h")).isEmpty();
        userProfiles.recordSelection(request.userId(), termId, productId, null, null);
        intelligence.cacheResponse(request, "wireless h", previous);

        assertThat(smartSearchEngine.search(request).metrics().cacheHit()).isFalse();
        assertThat(smartSearchEngine.search(request).metrics().cacheHit()).isTrue();
    }

    @Test
    void smartEndpointReturnsRankedExactRelatedTypoAndIntentParameterSections() throws Exception {
        // 1. Exact prefix + graph related + cache hit on second identical call
        SearchResponse first = smartSearchEngine.search(new SearchRequest("wireless h", 5, "demo-audio-lover", "s1", true));
        SearchResponse second = smartSearchEngine.search(new SearchRequest("wireless h", 5, "demo-audio-lover", "s1", true));

        assertThat(first.suggestions()).isNotEmpty();
        assertThat(first.suggestions()).allMatch(c -> c.normalizedText().startsWith("wireless h"));
        assertThat(first.relatedSuggestions()).isNotEmpty();
        assertThat(second.metrics().cacheHit()).isTrue();

        // 2. Typo fallback for misspelled prefix
        mockMvc.perform(get("/api/v1/search/smart").param("q", "wirelesz").param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suggestions.length()", is(0)))
                .andExpect(jsonPath("$.metrics.typoFallbackUsed", is(true)))
                .andExpect(jsonPath("$.typoSuggestions.length()", greaterThan(0)));

        // 3. Intent-aware dynamic budget completion
        mockMvc.perform(get("/api/v1/search/smart")
                        .param("q", "best laptop under 8")
                        .param("userId", "demo-laptop-pro")
                        .param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.detectedIntent.category", is("Laptops")))
                .andExpect(jsonPath("$.parameterSuggestions.length()", greaterThan(0)))
                .andExpect(jsonPath("$.flexibleParameterSuggestions.length()", greaterThan(0)));

        // 4. Selection event updates profile version and invalidates old cache
        int chosenTermId = first.suggestions().get(0).termId();
        int chosenProductId = first.suggestions().get(0).productId();
        SelectionRequest sel = new SelectionRequest("demo-audio-lover", chosenTermId, chosenProductId, "wireless h", "Audio", 25000);
        mockMvc.perform(post("/api/v1/search/selection")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sel)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recorded", is(true)))
                .andExpect(jsonPath("$.profileVersion", greaterThan(1)));

        mockMvc.perform(get("/api/v1/users/demo-audio-lover/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId", is("demo-audio-lover")))
                .andExpect(jsonPath("$.recentSearches", notNullValue()));
    }

    @Test
    void handlesConcurrentSmartQueriesAndUpdatesSafely() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<SearchResponse>> tasks = new ArrayList<>();
            String[] queries = {"wireless", "best laptop", "sony", "hair", "skin", "best laptop under 8", "apple", "samsung"};
            for (int i = 0; i < 40; i++) {
                final String q = queries[i % queries.length];
                final String user = "concurrent-user-" + (i % 4);
                tasks.add(() -> smartSearchEngine.search(new SearchRequest(q, 5, user, "sess-" + user, true)));
            }
            List<Future<SearchResponse>> futures = pool.invokeAll(tasks);
            for (Future<SearchResponse> f : futures) {
                assertThat(f.get().engine()).isEqualTo("SMART");
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
