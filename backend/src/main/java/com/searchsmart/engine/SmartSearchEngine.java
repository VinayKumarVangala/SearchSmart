package com.searchsmart.engine;

import com.searchsmart.data.SearchDataStore;
import com.searchsmart.data.TextNormalizer;
import com.searchsmart.dto.SearchMetrics;
import com.searchsmart.dto.SearchRequest;
import com.searchsmart.dto.SearchResponse;
import com.searchsmart.index.IncrementalTrieNavigator;
import com.searchsmart.index.TrieIndex;
import com.searchsmart.metrics.MetricsCollector;
import com.searchsmart.model.SearchTerm;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Optimised Trie-based search engine.
 *
 * Uses the shared Startup TrieIndex + IncrementalTrieNavigator for exact-prefix retrieval
 * and delegates ranking, personalisation, relationship graph enrichment, bounded LRU caching,
 * typo fallback, and intent parameter completion to the injected SmartSearchIntelligence bean.
 */
@Service
public final class SmartSearchEngine implements SearchEngine {

    private final SearchDataStore dataStore;
    private final SmartSearchIntelligence intelligence;
    private final MetricsCollector metricsCollector;

    public SmartSearchEngine(
            SearchDataStore dataStore,
            SmartSearchIntelligence intelligence,
            MetricsCollector metricsCollector
    ) {
        this.dataStore = dataStore;
        this.intelligence = intelligence;
        this.metricsCollector = metricsCollector;
    }

    @Override
    public String engineName() {
        return "SMART";
    }

    /**
     * Pure retrieval-only Trie exact-prefix lookup returning all exact-prefix matching SearchTerms
     * in canonical dictionary order. Used in equivalence tests and fair retrieval benchmarks.
     */
    public List<SearchTerm> retrieveExactPrefixTerms(String rawQuery) {
        TrieIndex.PrefixRetrievalResult result = dataStore.getTrieIndex().findExactPrefixCandidates(rawQuery);
        return resolveTerms(result.matchedTermIds());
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
                    "Optimised Smart Search: enter a prefix to run Trie retrieval and contextual ranking."
            );
        }

        long totalStart = System.nanoTime();

        // 1. Check user/profile-safe LRU cache first
        Optional<SearchResponse> cached = intelligence.lookupCache(request, normalizedQuery);
        if (cached.isPresent()) {
            long totalEnd = System.nanoTime();
            SearchResponse hit = cached.get();
            SearchMetrics hitMetrics = new SearchMetrics(
                    totalEnd - totalStart,
                    0L,
                    totalEnd - totalStart,
                    hit.metrics().candidateCount(),
                    hit.suggestions().size(),
                    0,
                    0,
                    true,
                    false,
                    0,
                    hit.metrics().typoFallbackUsed()
            );
            metricsCollector.recordSmart(request.sessionId(), hitMetrics);
            return new SearchResponse(
                    hit.engine(),
                    request.query(),
                    normalizedQuery,
                    request.userId(),
                    hit.suggestions(),
                    hit.relatedSuggestions(),
                    hit.typoSuggestions(),
                    hit.parameterSuggestions(),
                    hit.flexibleParameterSuggestions(),
                    hit.detectedIntent(),
                    hitMetrics,
                    hit.rankingNote()
            );
        }

        // 2. Exact-prefix Trie retrieval (with optional incremental traversal)
        long retrievalStart = System.nanoTime();
        TrieIndex.PrefixRetrievalResult trieResult;
        boolean incrementalHit = false;
        int charsReused = 0;

        if (request.incremental() && request.sessionId() != null && !request.sessionId().isBlank()) {
            IncrementalTrieNavigator.NavigationResult nav =
                    dataStore.getIncrementalTrieNavigator().navigate(request.sessionId(), normalizedQuery);
            incrementalHit = nav.incrementalReused();
            charsReused = nav.charsReused();
            trieResult = dataStore.getTrieIndex().collectBoundedFromNode(nav.node(), nav.prefixStepsVisited());
        } else {
            trieResult = dataStore.getTrieIndex().findBoundedTopCandidates(normalizedQuery);
        }
        List<SearchTerm> exactTerms = resolveTerms(trieResult.matchedTermIds());
        long retrievalEnd = System.nanoTime();

        // 3. Smart intelligence pipeline (ranking, graph, personalisation, typo fallback, intent params)
        long intelligenceStart = System.nanoTime();
        SmartSearchIntelligence.IntelligenceOutcome outcome =
                intelligence.enrichAndRank(request, normalizedQuery, exactTerms);
        long intelligenceEnd = System.nanoTime();

        // 4. Record activity statistics (shared popularity + trending store)
        intelligence.recordSearchActivity(
                request,
                normalizedQuery,
                outcome.rankedExactSuggestions(),
                outcome.detectedIntent()
        );

        long totalEnd = System.nanoTime();

        SearchMetrics metrics = new SearchMetrics(
                totalEnd - totalStart,
                retrievalEnd - retrievalStart,
                intelligenceEnd - intelligenceStart,
                trieResult.totalSubtreeMatches(),
                outcome.rankedExactSuggestions().size(),
                0,
                trieResult.trieNodesVisited(),
                false,
                incrementalHit,
                charsReused,
                outcome.typoFallbackUsed()
        );

        SearchResponse response = new SearchResponse(
                engineName(),
                request.query(),
                normalizedQuery,
                request.userId(),
                outcome.rankedExactSuggestions(),
                outcome.relatedSuggestions(),
                outcome.typoSuggestions(),
                outcome.strictParameterSuggestions(),
                outcome.flexibleParameterSuggestions(),
                outcome.detectedIntent(),
                metrics,
                outcome.rankingNote()
        );

        intelligence.cacheResponse(request, normalizedQuery, response);
        metricsCollector.recordSmart(request.sessionId(), metrics);
        return response;
    }

    private List<SearchTerm> resolveTerms(List<Integer> termIds) {
        if (termIds.isEmpty()) {
            return List.of();
        }
        List<SearchTerm> terms = new ArrayList<>(termIds.size());
        for (int termId : termIds) {
            SearchTerm term = dataStore.getTerm(termId);
            if (term != null) {
                terms.add(term);
            }
        }
        return terms;
    }
}
