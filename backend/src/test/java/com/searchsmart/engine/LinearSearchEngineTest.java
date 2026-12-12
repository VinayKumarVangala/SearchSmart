package com.searchsmart.engine;

import com.searchsmart.config.SearchSmartProperties;
import com.searchsmart.data.SearchDataStore;
import com.searchsmart.dto.SearchRequest;
import com.searchsmart.dto.SearchResponse;
import com.searchsmart.metrics.MetricsCollector;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LinearSearchEngineTest {

    private static SearchDataStore dataStore;
    private static LinearSearchEngine linearEngine;

    @BeforeAll
    static void setUpAll() {
        SearchSmartProperties props = new SearchSmartProperties();
        dataStore = new SearchDataStore(props);
        dataStore.loadDataset(20260412L, 12000, 64);
        linearEngine = new LinearSearchEngine(dataStore, new MetricsCollector(dataStore));
    }

    @Test
    void returnsDictionaryOrderExactPrefixMatchesWithinLimit() {
        SearchResponse response = linearEngine.search(new SearchRequest("wire", 5, "anonymous"));

        assertThat(response.engine()).isEqualTo("LINEAR");
        assertThat(response.suggestions()).hasSize(5);
        assertThat(response.metrics().termsScanned()).isEqualTo(dataStore.getDictionary().size());
        assertThat(response.metrics().trieNodesVisited()).isZero();
        assertThat(response.metrics().cacheHit()).isFalse();
        assertThat(response.relatedSuggestions()).isEmpty();
        assertThat(response.typoSuggestions()).isEmpty();

        for (int i = 0; i < response.suggestions().size(); i++) {
            assertThat(response.suggestions().get(i).normalizedText()).startsWith("wire");
            if (i > 0) {
                String prev = response.suggestions().get(i - 1).normalizedText();
                String curr = response.suggestions().get(i).normalizedText();
                assertThat(prev.compareTo(curr)).isLessThan(0);
            }
        }
    }
}
