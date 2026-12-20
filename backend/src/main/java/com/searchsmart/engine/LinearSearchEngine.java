package com.searchsmart.engine;

import com.searchsmart.data.SearchDataStore;
import com.searchsmart.data.TextNormalizer;
import com.searchsmart.dto.SearchCandidate;
import com.searchsmart.dto.SearchMetrics;
import com.searchsmart.dto.SearchRequest;
import com.searchsmart.dto.SearchResponse;
import com.searchsmart.metrics.MetricsCollector;
import com.searchsmart.model.Product;
import com.searchsmart.model.SearchTerm;
import com.searchsmart.model.SuggestionSource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Naive linear-search baseline engine.
 *
 * Strictly scans the shared canonical dictionary linearly using exact prefix matching
 * (startsWith), returning the first K matches in dictionary order.
 *
 * Never calls Trie, cache, graph, ranking, or user-personalisation services.
 */
@Service
public final class LinearSearchEngine implements SearchEngine {

    private final SearchDataStore dataStore;
    private final MetricsCollector metricsCollector;

    public LinearSearchEngine(SearchDataStore dataStore, MetricsCollector metricsCollector) {
        this.dataStore = dataStore;
        this.metricsCollector = metricsCollector;
    }

    @Override
    public String engineName() {
        return "LINEAR";
    }

    /**
     * Pure retrieval-only linear prefix scan returning all exact-prefix matching SearchTerms
     * in canonical dictionary order. Used both by search() and fair retrieval benchmarks.
     */
    public List<SearchTerm> retrieveExactPrefixTerms(String rawQuery) {
        String normalizedQuery = TextNormalizer.normalizeQuery(rawQuery);
        if (normalizedQuery.isEmpty()) {
            return List.of();
        }
        List<SearchTerm> dictionary = dataStore.getDictionary();
        List<SearchTerm> matches = new ArrayList<>();
        for (int i = 0; i < dictionary.size(); i++) {
            SearchTerm term = dictionary.get(i);
            if (term.normalizedText().startsWith(normalizedQuery)) {
                matches.add(term);
            }
        }
        return matches;
    }

    @Override
    public SearchResponse search(SearchRequest request) {
        String normalizedQuery = TextNormalizer.normalizeQuery(request.query());
        if (normalizedQuery.isEmpty()) {
            SearchMetrics emptyMetrics = new SearchMetrics(0, 0, 0, 0, 0, 0, 0, false, false, 0, false);
            return new SearchResponse(
                    engineName(),
                    request.query() == null ? "" : request.query(),
                    "",
                    request.userId(),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    null,
                    emptyMetrics,
                    "Naive linear scan: enter a query prefix to scan the dictionary."
            );
        }

        List<SearchTerm> dictionary = dataStore.getDictionary();
        int termsScanned = dictionary.size();

        long startNanos = System.nanoTime();
        List<SearchTerm> exactMatches = new ArrayList<>();
        for (int i = 0; i < dictionary.size(); i++) {
            SearchTerm term = dictionary.get(i);
            if (term.normalizedText().startsWith(normalizedQuery)) {
                exactMatches.add(term);
            }
        }
        long retrievalEndNanos = System.nanoTime();

        int limit = Math.max(1, request.limit());
        int returnedSize = Math.min(limit, exactMatches.size());
        List<SearchCandidate> suggestions = new ArrayList<>(returnedSize);
        for (int i = 0; i < returnedSize; i++) {
            SearchTerm term = exactMatches.get(i);
            Product product = dataStore.getProduct(term.productId());
            suggestions.add(new SearchCandidate(
                    term.id(),
                    term.text(),
                    term.normalizedText(),
                    term.productId(),
                    product != null ? product.name() : term.text(),
                    product != null ? product.brand() : "Unknown",
                    product != null ? product.category() : "General",
                    product != null ? product.priceInr() : 0,
                    term.type(),
                    SuggestionSource.EXACT_PREFIX_LINEAR,
                    0.0,
                    null,
                    "Dictionary order prefix match #" + (i + 1) + " (no ranking or personalisation)",
                    null
            ));
        }
        long endNanos = System.nanoTime();

        SearchMetrics metrics = new SearchMetrics(
                endNanos - startNanos,
                retrievalEndNanos - startNanos,
                0L,
                exactMatches.size(),
                suggestions.size(),
                termsScanned,
                0,
                false,
                false,
                0,
                false
        );
        metricsCollector.recordLinear(request.sessionId(), metrics);

        return new SearchResponse(
                engineName(),
                request.query(),
                normalizedQuery,
                request.userId(),
                List.copyOf(suggestions),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                null,
                metrics,
                "Naive Linear Search scans all " + termsScanned + " dictionary entries and returns the first "
                        + returnedSize + " matches in alphabetical dictionary order without ranking or personalisation."
        );
    }
}
