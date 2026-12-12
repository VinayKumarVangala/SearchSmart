package com.searchsmart.engine;

import com.searchsmart.config.SearchSmartProperties;
import com.searchsmart.data.SearchDataStore;
import com.searchsmart.metrics.MetricsCollector;
import com.searchsmart.model.SearchTerm;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Core DSA invariant test: verifies that LinearSearchEngine and Trie-based SmartSearchEngine
 * return 100% equivalent exact-prefix candidate sets before smart ranking across a deterministic corpus.
 */
class RetrievalEquivalenceTest {

    private static LinearSearchEngine linearEngine;
    private static SmartSearchEngine smartEngine;

    @BeforeAll
    static void setUpAll() {
        SearchSmartProperties props = new SearchSmartProperties();
        SearchDataStore dataStore = new SearchDataStore(props);
        dataStore.loadDataset(20260412L, 12000, 64);
        MetricsCollector metrics = new MetricsCollector(dataStore);
        linearEngine = new LinearSearchEngine(dataStore, metrics);
        smartEngine = new SmartSearchEngine(dataStore, new FoundationSmartIntelligence(dataStore), metrics);
    }

    @Test
    void linearAndTrieReturnIdenticalExactPrefixCandidateSetsAcrossCorpus() {
        List<String> queryCorpus = List.of(
                "a", "ap", "apple", "apple ", "asus", "best", "best laptop",
                "best laptop under", "hair", "hair care", "wireless", "wireless h",
                "wireless headphones", "sony", "samsung", "skin", "sunscreen",
                "air fryer", "smartwatch", "mechanical keyboard", "zzz_no_match"
        );

        for (String query : queryCorpus) {
            List<Integer> linearIds = linearEngine.retrieveExactPrefixTerms(query)
                    .stream().map(SearchTerm::id).toList();
            List<Integer> trieIds = smartEngine.retrieveExactPrefixTerms(query)
                    .stream().map(SearchTerm::id).toList();

            assertThat(trieIds)
                    .as("Exact-prefix candidate mismatch for query '%s'", query)
                    .containsExactlyElementsOf(linearIds);
        }
    }
}
